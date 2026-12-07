package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.IceCandidateRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class CallRepository(
    private val db: FirebaseFirestore
) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in before starting or joining a call." }
        return uid
    }

    suspend fun createCall(
        callerId: String,
        callerName: String,
        calleeId: String,
        calleeName: String,
        callType: CallType
    ): Result<CallSession> {
        val callId = "call_" + UUID.randomUUID().toString().replace("-", "").take(14)
        return try {
            val uid = requireUserId()
            check(uid == callerId)
            val payload = mapOf(
                "callerId" to callerId,
                "callerName" to callerName.take(60),
                "calleeId" to calleeId,
                "calleeName" to calleeName.take(60),
                "callType" to callType.name,
                "status" to CallStatus.RINGING.name,
                "participantUids" to listOf(callerId, calleeId),
                "durationSeconds" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("calls").document(callId).set(payload).await()
            val session = CallSession(
                id = callId,
                callerId = callerId,
                callerName = callerName,
                calleeId = calleeId,
                calleeName = calleeName,
                callType = callType.name,
                status = CallStatus.RINGING.name,
                participantUids = listOf(callerId, calleeId)
            )
            Result.success(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId")
            Result.failure(e)
        }
    }

    fun observeCall(callId: String): Flow<CallSession?> = flow {
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.GET, "calls/$callId")
                    throw e
                }
        )
    }

    fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateRecord>> = flow {
        emitAll(
            db.collection("calls").document(callId).collection("iceCandidates")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { it.toObjects(IceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.LIST, "calls/$callId/iceCandidates")
                    throw e
                }
        )
    }

    suspend fun updateOfferSdp(callId: String, sdp: String): Result<Unit> = updateCallFields(
        callId,
        mapOf("offerSdp" to sdp.take(40000), "updatedAt" to FieldValue.serverTimestamp())
    )

    suspend fun updateAnswerSdp(callId: String, sdp: String): Result<Unit> = updateCallFields(
        callId,
        mapOf(
            "answerSdp" to sdp.take(40000),
            "status" to CallStatus.ACTIVE.name,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    )

    suspend fun updateCallStatus(callId: String, status: CallStatus, durationSeconds: Long = 0L): Result<Unit> =
        updateCallFields(
            callId,
            mapOf(
                "status" to status.name,
                "durationSeconds" to durationSeconds.coerceIn(0L, 86400L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("calls").document(callId).collection("iceCandidates").document().set(
                mapOf(
                    "senderId" to uid,
                    "participantUids" to participantUids,
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                    "candidate" to candidate.take(2000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/iceCandidates")
            Result.failure(e)
        }
    }

    private suspend fun updateCallFields(callId: String, fields: Map<String, Any>): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(fields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val statusTarget = fields["status"] as? String
            val isTerminalWrite = statusTarget in listOf(
                CallStatus.ENDED.name,
                CallStatus.DECLINED.name,
                CallStatus.MISSED.name
            )
            if (isTerminalWrite && e is com.google.firebase.firestore.FirebaseFirestoreException &&
                e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                return Result.success(Unit)
            }
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }
}
