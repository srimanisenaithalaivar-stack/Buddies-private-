package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.LruCache
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BuddiesMediaUtils {

    private val bitmapCache: LruCache<String, Bitmap> by lazy {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8 * 1024, 32 * 1024)
        object : LruCache<String, Bitmap>(maxKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return (value.byteCount / 1024).coerceAtLeast(1)
            }
        }
    }

    private fun cacheKey(base64: String): String {
        val head = base64.take(24)
        val tail = base64.takeLast(24)
        return "${base64.length}:${base64.hashCode()}:$head:$tail"
    }

    fun getCachedBitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        val key = cacheKey(base64)
        val cached = bitmapCache.get(key)
        return if (cached != null && !cached.isRecycled) cached else null
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.trim().lowercase(Locale.US).toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun compressImageUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
        quality: Int = 72,
        maxBytes: Int = 420_000
    ): String? = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        var original: Bitmap? = null
        var scaled: Bitmap? = null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: return@withContext null

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            var inSample = 1
            while ((bounds.outWidth / inSample) > maxDimension * 2 ||
                (bounds.outHeight / inSample) > maxDimension * 2
            ) {
                inSample *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            original = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            val scale = minOf(
                maxDimension.toFloat() / original.width.coerceAtLeast(1),
                maxDimension.toFloat() / original.height.coerceAtLeast(1),
                1f
            )
            val targetW = (original.width * scale).toInt().coerceAtLeast(1)
            val targetH = (original.height * scale).toInt().coerceAtLeast(1)
            scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(original, targetW, targetH, true)
            } else {
                original
            }

            var currentQuality = quality
            var compressed: ByteArray
            do {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, currentQuality, out)
                compressed = out.toByteArray()
                currentQuality -= 10
            } while (compressed.size > maxBytes && currentQuality >= 25)

            if (compressed.size > maxBytes) return@withContext null
            Base64.encodeToString(compressed, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        } finally {
            if (scaled != null && scaled !== original && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (original != null && !original.isRecycled) {
                original.recycle()
            }
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        getCachedBitmap(base64)?.let { return it }
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            bitmapCache.put(cacheKey(base64), bmp)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun decodeBase64BitmapAsync(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        getCachedBitmap(base64)?.let { return it }
        return withContext(Dispatchers.Default) {
            decodeBase64Bitmap(base64)
        }
    }

    suspend fun readDocumentInfo(
        context: Context,
        uri: Uri,
        maxPayloadBytes: Int = 450_000
    ): Triple<String, String, String?> = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        var name = "Document"
        var declaredSize = -1L
        try {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        name = cursor.getString(nameIdx) ?: name
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        declaredSize = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (declaredSize > maxPayloadBytes) {
            return@withContext Triple(name, mime, null)
        }

        val bytes = try {
            resolver.openInputStream(uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxPayloadBytes) {
                        return@use null
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
        val b64 = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
        Triple(name, mime, b64)
    }

    fun readFileBase64(file: File, maxBytes: Int = 500_000): String? {
        if (!file.exists() || file.length() > maxBytes) return null
        return try {
            val bytes = file.readBytes()
            if (bytes.size > maxBytes) null else Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    fun writeBase64ToTempFile(context: Context, fileName: String, base64: String): File? {
        return try {
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").ifBlank { "file.bin" }
            val dir = File(context.applicationContext.cacheDir, "shared_media").apply { mkdirs() }
            val outFile = File(dir, safeName)
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile
        } catch (_: Throwable) {
            null
        }
    }

    fun writeBase64ToTempAudio(context: Context, id: String, base64: String): File? {
        return try {
            val safeId = id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val outFile = File(context.applicationContext.cacheDir, "voice_$safeId.m4a")
            if (!outFile.exists()) {
                val bytes = Base64.decode(base64, Base64.DEFAULT)
                FileOutputStream(outFile).use { it.write(bytes) }
            }
            outFile
        } catch (_: Throwable) {
            null
        }
    }

    fun formatTimestamp(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return ""
        return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
    }

    fun formatRelativeDay(ts: Timestamp?): String {
        val date = ts?.toDate() ?: return ""
        val now = Date()
        val sameDay = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(date) ==
            SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(now)
        return if (sameDay) {
            SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
        } else {
            SimpleDateFormat("dd MMM", Locale.getDefault()).format(date)
        }
    }

    fun formatDuration(seconds: Long): String {
        val clamped = seconds.coerceAtLeast(0L)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }
}

class VoiceNoteRecorder(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L

    suspend fun start(): Boolean = withContext(Dispatchers.IO) {
        cleanupInternal()
        try {
            val file = File(appContext.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(32000)
            r.setAudioSamplingRate(16000)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            cleanupInternal()
            false
        }
    }

    suspend fun stopAndEncode(): Pair<String, Long>? = withContext(Dispatchers.IO) {
        try {
            val durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(500L)
            recorder?.stop()
            recorder?.release()
            recorder = null
            val file = outputFile ?: return@withContext null
            val b64 = BuddiesMediaUtils.readFileBase64(file)
            file.delete()
            outputFile = null
            if (b64 != null) b64 to durationMs else null
        } catch (_: Exception) {
            cleanupInternal()
            null
        }
    }

    fun cancel() {
        cleanupInternal()
    }

    private fun cleanupInternal() {
        try {
            recorder?.reset()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        outputFile?.delete()
        outputFile = null
    }
}

class VoiceNotePlayer(private val context: Context) {
    private val appContext = context.applicationContext
    private var player: MediaPlayer? = null
    private var currentId: String? = null

    suspend fun togglePlay(id: String, base64: String, onFinished: () -> Unit): Boolean {
        if (currentId == id && player != null) {
            stop()
            return false
        }
        stop()
        val file = withContext(Dispatchers.IO) {
            BuddiesMediaUtils.writeBase64ToTempAudio(appContext, id, base64)
        } ?: return false

        return try {
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { readyPlayer ->
                try {
                    readyPlayer.start()
                } catch (_: Exception) {
                    stop()
                    onFinished()
                }
            }
            mp.setOnCompletionListener {
                stop()
                onFinished()
            }
            mp.setOnErrorListener { _, _, _ ->
                stop()
                onFinished()
                true
            }
            player = mp
            currentId = id
            mp.prepareAsync()
            true
        } catch (_: Exception) {
            stop()
            false
        }
    }

    fun stop() {
        val old = player
        player = null
        currentId = null
        try {
            if (old?.isPlaying == true) old.stop()
        } catch (_: Exception) {
        }
        try {
            old?.release()
        } catch (_: Exception) {
        }
    }
}
