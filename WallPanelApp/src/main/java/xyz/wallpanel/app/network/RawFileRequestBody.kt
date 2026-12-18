package xyz.wallpanel.app.network

import com.koushikdutta.async.DataEmitter
import com.koushikdutta.async.DataSink
import com.koushikdutta.async.callback.CompletedCallback
import com.koushikdutta.async.http.AsyncHttpRequest
import com.koushikdutta.async.http.body.AsyncHttpRequestBody
import timber.log.Timber
import java.io.File
import java.io.FileOutputStream

/**
 * Streams raw binary HTTP request bodies (e.g. .apk uploads) directly to a File
 * without buffering the entire payload in RAM.
 */
class RawFileRequestBody(private val targetFile: File) : AsyncHttpRequestBody<File> {

    private var totalBytes: Int = 0

    override fun parse(emitter: DataEmitter, completed: CompletedCallback) {
        try {
            if (targetFile.exists()) targetFile.delete()
            val out = FileOutputStream(targetFile)
            emitter.setDataCallback { _, bb ->
                try {
                    val chunk = bb.allByteArray
                    if (chunk.isNotEmpty()) {
                        out.write(chunk)
                        totalBytes += chunk.size
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Error writing uploaded chunk to ${targetFile.name}")
                }
            }
            emitter.setEndCallback { ex ->
                try {
                    out.flush()
                    out.close()
                } catch (_: Exception) {
                }
                completed.onCompleted(ex)
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to open upload target file")
            completed.onCompleted(e)
        }
    }

    override fun write(request: AsyncHttpRequest, sink: DataSink, completed: CompletedCallback) {
        completed.onCompleted(null)
    }

    override fun getContentType(): String = "application/octet-stream"

    override fun readFullyOnRequest(): Boolean = true

    override fun length(): Int = totalBytes

    override fun get(): File = targetFile
}
