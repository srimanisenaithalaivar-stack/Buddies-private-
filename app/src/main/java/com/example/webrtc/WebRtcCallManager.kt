package com.example.webrtc

import android.content.Context
import android.media.AudioManager
import android.util.Log
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.repository.CallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "WebRtcCallManager"
private const val RING_TIMEOUT_MS = 45_000L

data class ActiveCallUiState(
    val session: CallSession? = null,
    val isCaller: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isFrontCamera: Boolean = true,
    val connectionLabel: String = "Connecting...",
    val durationSeconds: Long = 0L
)

class WebRtcCallManager(
    context: Context,
    private val callRepository: CallRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rtcDisposalExecutor = Executors.newSingleThreadExecutor()
    private val sessionGen = AtomicLong(0L)

    private val _callState = MutableStateFlow<ActiveCallUiState?>(null)
    val callState: StateFlow<ActiveCallUiState?> = _callState.asStateFlow()

    val eglBase: EglBase by lazy { EglBase.create() }
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var callObserverJob: Job? = null
    private var iceObserverJob: Job? = null
    private var timerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private val appliedIceIds = mutableSetOf<String>()
    private var remoteSdpApplied = false
    private var activeCallId: String? = null
    private var factoryInitialized = false

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
    )

    private fun ensureFactory() {
        if (factory != null) return
        if (!factoryInitialized) {
            val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
            PeerConnectionFactory.initialize(initOptions)
            factoryInitialized = true
        }
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer?) {
        val prev = localRenderer
        if (prev != null && prev !== renderer) {
            try {
                localVideoTrack?.removeSink(prev)
            } catch (_: Exception) {
            }
        }
        localRenderer = renderer
        if (renderer != null) {
            try {
                localVideoTrack?.addSink(renderer)
            } catch (_: Exception) {
            }
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer?) {
        val prev = remoteRenderer
        if (prev != null && prev !== renderer) {
            try {
                remoteVideoTrack?.removeSink(prev)
            } catch (_: Exception) {
            }
        }
        remoteRenderer = renderer
        if (renderer != null) {
            try {
                remoteVideoTrack?.addSink(renderer)
            } catch (_: Exception) {
            }
        }
    }

    fun startOutgoingCall(session: CallSession, currentUid: String) {
        val currentGen = sessionGen.incrementAndGet()
        cleanupSessionOnly()
        activeCallId = session.id
        remoteSdpApplied = false
        appliedIceIds.clear()
        val isVideo = session.parsedCallType == CallType.VIDEO
        _callState.value = ActiveCallUiState(
            session = session,
            isCaller = true,
            isSpeakerOn = isVideo,
            isCameraEnabled = isVideo,
            connectionLabel = "Calling ${session.calleeName}..."
        )
        setupAudioRouting(isVideo)
        initPeerConnection(session, currentGen, isVideo)
        createAndSendOffer(session, currentGen)
        observeSignaling(session.id, currentUid, isCaller = true, expectedGen = currentGen)

        ringTimeoutJob = scope.launch {
            delay(RING_TIMEOUT_MS)
            val state = _callState.value
            if (sessionGen.get() == currentGen &&
                state?.session?.id == session.id &&
                state.session.parsedStatus == CallStatus.RINGING
            ) {
                callRepository.updateCallStatus(session.id, CallStatus.MISSED, 0L)
                endLocalResourcesOnly()
            }
        }
    }

    fun acceptIncomingCall(session: CallSession, currentUid: String) {
        val currentGen = sessionGen.incrementAndGet()
        cleanupSessionOnly()
        activeCallId = session.id
        remoteSdpApplied = false
        appliedIceIds.clear()
        val isVideo = session.parsedCallType == CallType.VIDEO
        _callState.value = ActiveCallUiState(
            session = session,
            isCaller = false,
            isSpeakerOn = isVideo,
            isCameraEnabled = isVideo,
            connectionLabel = "Connecting..."
        )
        setupAudioRouting(isVideo)
        initPeerConnection(session, currentGen, isVideo)
        observeSignaling(session.id, currentUid, isCaller = false, expectedGen = currentGen)
    }

    private fun initPeerConnection(session: CallSession, expectedGen: Long, isVideo: Boolean) {
        try {
            ensureFactory()
            val f = factory ?: return
            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }
            peerConnection = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    scope.launch {
                        if (sessionGen.get() != expectedGen) return@launch
                        when (state) {
                            PeerConnection.IceConnectionState.CONNECTED,
                            PeerConnection.IceConnectionState.COMPLETED -> {
                                ringTimeoutJob?.cancel()
                                _callState.value = _callState.value?.copy(connectionLabel = "Connected")
                                startDurationTimer()
                            }
                            PeerConnection.IceConnectionState.DISCONNECTED -> {
                                _callState.value = _callState.value?.copy(connectionLabel = "Reconnecting...")
                            }
                            PeerConnection.IceConnectionState.FAILED -> {
                                _callState.value = _callState.value?.copy(connectionLabel = "Connection failed (TURN may be required)")
                            }
                            else -> {}
                        }
                    }
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidate(candidate: IceCandidate?) {
                    candidate ?: return
                    scope.launch {
                        if (sessionGen.get() != expectedGen) return@launch
                        callRepository.addIceCandidate(
                            callId = session.id,
                            participantUids = session.participantUids,
                            sdpMid = candidate.sdpMid ?: "0",
                            sdpMLineIndex = candidate.sdpMLineIndex,
                            candidate = candidate.sdp
                        )
                    }
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {
                    val track = stream?.videoTracks?.firstOrNull() ?: return
                    scope.launch {
                        if (sessionGen.get() != expectedGen) return@launch
                        remoteVideoTrack = track
                        remoteRenderer?.let {
                            try { track.addSink(it) } catch (_: Exception) {}
                        }
                    }
                }
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(channel: DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) {
                        scope.launch {
                            if (sessionGen.get() != expectedGen) return@launch
                            remoteVideoTrack = track
                            remoteRenderer?.let {
                                try { track.addSink(it) } catch (_: Exception) {}
                            }
                        }
                    }
                }
            })

            val audioConstraints = MediaConstraints()
            audioSource = f.createAudioSource(audioConstraints)
            localAudioTrack = f.createAudioTrack("ARDAMSa0", audioSource).apply {
                setEnabled(true)
            }
            peerConnection?.addTrack(localAudioTrack, listOf("ARDAMS"))

            if (isVideo) {
                startVideoTrack(f, useFront = true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "WebRTC initialization warning", e)
            _callState.value = _callState.value?.copy(connectionLabel = "Audio/Video init error")
        }
    }

    private fun startVideoTrack(f: PeerConnectionFactory, useFront: Boolean) {
        try {
            val enumerator = Camera2Enumerator(appContext)
            val deviceNames = enumerator.deviceNames
            val chosen = deviceNames.firstOrNull {
                if (useFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it)
            } ?: deviceNames.firstOrNull() ?: return

            val capturer = enumerator.createCapturer(chosen, null) ?: return
            videoCapturer = capturer
            surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
            videoSource = f.createVideoSource(capturer.isScreencast)
            capturer.initialize(surfaceTextureHelper, appContext, videoSource?.capturerObserver)
            capturer.startCapture(640, 480, 24)
            localVideoTrack = f.createVideoTrack("ARDAMSv0", videoSource).apply {
                setEnabled(true)
                localRenderer?.let {
                    try { addSink(it) } catch (_: Exception) {}
                }
            }
            peerConnection?.addTrack(localVideoTrack, listOf("ARDAMS"))
        } catch (e: Exception) {
            Log.w(TAG, "Camera unavailable on this device: ${e.message}")
        }
    }

    private fun createAndSendOffer(session: CallSession, expectedGen: Long) {
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", (session.parsedCallType == CallType.VIDEO).toString()))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                desc ?: return
                scope.launch {
                    if (sessionGen.get() != expectedGen) return@launch
                    val activePc = peerConnection ?: return@launch
                    activePc.setLocalDescription(SimpleSdpObserver(), desc)
                    callRepository.updateOfferSdp(session.id, desc.description)
                }
            }
        }, constraints)
    }

    private fun observeSignaling(callId: String, currentUid: String, isCaller: Boolean, expectedGen: Long) {
        callObserverJob?.cancel()
        callObserverJob = scope.launch {
            callRepository.observeCall(callId)
                .catch { e -> Log.w(TAG, "Call observe error: ${e.message}") }
                .collect { session ->
                    if (session == null || sessionGen.get() != expectedGen) return@collect
                    _callState.value = _callState.value?.copy(session = session)
                    val pc = peerConnection
                    if (!remoteSdpApplied && pc != null) {
                        if (isCaller && !session.answerSdp.isNullOrBlank()) {
                            remoteSdpApplied = true
                            val answer = SessionDescription(SessionDescription.Type.ANSWER, session.answerSdp)
                            pc.setRemoteDescription(SimpleSdpObserver(), answer)
                        } else if (!isCaller && !session.offerSdp.isNullOrBlank()) {
                            remoteSdpApplied = true
                            val offer = SessionDescription(SessionDescription.Type.OFFER, session.offerSdp)
                            pc.setRemoteDescription(object : SimpleSdpObserver() {
                                override fun onSetSuccess() {
                                    val constraints = MediaConstraints()
                                    scope.launch {
                                        if (sessionGen.get() != expectedGen) return@launch
                                        val activePc = peerConnection ?: return@launch
                                        activePc.createAnswer(object : SimpleSdpObserver() {
                                            override fun onCreateSuccess(desc: SessionDescription?) {
                                                desc ?: return
                                                scope.launch {
                                                    if (sessionGen.get() != expectedGen) return@launch
                                                    peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                                                    callRepository.updateAnswerSdp(callId, desc.description)
                                                }
                                            }
                                        }, constraints)
                                    }
                                }
                            }, offer)
                        }
                    }
                    when (session.parsedStatus) {
                        CallStatus.ACTIVE -> {
                            ringTimeoutJob?.cancel()
                            _callState.value = _callState.value?.copy(connectionLabel = "Connected")
                            startDurationTimer()
                        }
                        CallStatus.ENDED, CallStatus.DECLINED, CallStatus.MISSED -> {
                            endLocalResourcesOnly()
                        }
                        else -> {}
                    }
                }
        }

        iceObserverJob?.cancel()
        iceObserverJob = scope.launch {
            callRepository.observeIceCandidates(callId, currentUid)
                .catch { e -> Log.w(TAG, "ICE observe error: ${e.message}") }
                .collect { list ->
                    if (sessionGen.get() != expectedGen) return@collect
                    val pc = peerConnection ?: return@collect
                    list.forEach { rec ->
                        if (rec.senderId != currentUid && rec.id !in appliedIceIds) {
                            appliedIceIds.add(rec.id)
                            try {
                                pc.addIceCandidate(
                                    IceCandidate(rec.sdpMid, rec.sdpMLineIndex.toInt(), rec.candidate)
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }
                }
        }
    }

    private fun startDurationTimer() {
        if (timerJob != null) return
        timerJob = scope.launch {
            while (true) {
                delay(1000L)
                val current = _callState.value ?: break
                _callState.value = current.copy(durationSeconds = current.durationSeconds + 1L)
            }
        }
    }

    fun toggleMute() {
        val current = _callState.value ?: return
        val next = !current.isMuted
        try {
            localAudioTrack?.setEnabled(!next)
        } catch (_: Exception) {
        }
        _callState.value = current.copy(isMuted = next)
    }

    fun toggleSpeaker() {
        val current = _callState.value ?: return
        val next = !current.isSpeakerOn
        setupAudioRouting(next)
        _callState.value = current.copy(isSpeakerOn = next)
    }

    fun toggleCamera() {
        val current = _callState.value ?: return
        val next = !current.isCameraEnabled
        try {
            localVideoTrack?.setEnabled(next)
        } catch (_: Exception) {
        }
        _callState.value = current.copy(isCameraEnabled = next)
    }

    fun switchCamera() {
        val current = _callState.value ?: return
        try {
            videoCapturer?.switchCamera(null)
        } catch (_: Exception) {
        }
        _callState.value = current.copy(isFrontCamera = !current.isFrontCamera)
    }

    fun endCall() {
        val state = _callState.value
        val callId = activeCallId ?: state?.session?.id
        val duration = state?.durationSeconds ?: 0L
        sessionGen.incrementAndGet()
        endLocalResourcesOnly()
        if (callId != null) {
            scope.launch {
                val targetStatus = if (state?.session?.parsedStatus == CallStatus.RINGING && state.isCaller) {
                    CallStatus.MISSED
                } else {
                    CallStatus.ENDED
                }
                callRepository.updateCallStatus(callId, targetStatus, duration)
            }
        }
    }

    private fun setupAudioRouting(speakerOn: Boolean) {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        } catch (_: Exception) {
        }
    }

    private fun endLocalResourcesOnly() {
        cleanupSessionOnly()
        _callState.value = null
    }

    private fun cleanupSessionOnly() {
        callObserverJob?.cancel()
        callObserverJob = null
        iceObserverJob?.cancel()
        iceObserverJob = null
        timerJob?.cancel()
        timerJob = null
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        activeCallId = null

        val cap = videoCapturer
        val sth = surfaceTextureHelper
        val vs = videoSource
        val asrc = audioSource
        val pc = peerConnection
        val lTrack = localVideoTrack
        val rTrack = remoteVideoTrack
        val lRenderer = localRenderer
        val rRenderer = remoteRenderer

        videoCapturer = null
        surfaceTextureHelper = null
        localVideoTrack = null
        remoteVideoTrack = null
        localAudioTrack = null
        videoSource = null
        audioSource = null
        peerConnection = null

        try {
            if (lRenderer != null) lTrack?.removeSink(lRenderer)
            if (rRenderer != null) rTrack?.removeSink(rRenderer)
        } catch (_: Exception) {
        }

        // Run native WebRTC teardown off the Main thread to prevent UI freezes
        rtcDisposalExecutor.execute {
            try {
                cap?.stopCapture()
                cap?.dispose()
            } catch (_: Exception) {
            }
            try {
                sth?.dispose()
            } catch (_: Exception) {
            }
            try {
                vs?.dispose()
                asrc?.dispose()
                pc?.close()
                pc?.dispose()
            } catch (_: Exception) {
            }
        }

        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = false
            am.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "SDP create failure: $error")
        }
        override fun onSetFailure(error: String?) {
            Log.w(TAG, "SDP set failure: $error")
        }
    }
}
