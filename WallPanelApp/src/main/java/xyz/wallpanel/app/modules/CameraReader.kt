/*
 * Copyright (c) 2022 WallPanel
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package xyz.wallpanel.app.modules

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import com.google.android.gms.vision.Frame
import com.google.android.gms.vision.barcode.Barcode
import com.google.android.gms.vision.barcode.BarcodeDetector
import com.google.android.gms.vision.face.FaceDetector
import com.jjoe64.motiondetection.motiondetection.AggregateLumaMotionDetection
import timber.log.Timber
import xyz.wallpanel.app.persistence.Configuration
import xyz.wallpanel.app.ui.views.CameraSourcePreview
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Modern AndroidX CameraX-backed CameraReader.
 * Replaces deprecated Camera1 + play-services-vision CameraSource while keeping
 * full API compatibility with WallPanelService and LiveCameraActivity.
 */
class CameraReader @Inject
constructor(private val context: Context) {

    private var cameraCallback: CameraCallback? = null
    private var faceDetector: FaceDetector? = null
    private var barcodeDetector: BarcodeDetector? = null
    private var lumaMotionDetector: AggregateLumaMotionDetection? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var previewUseCase: Preview? = null
    private var lifecycleOwner: InternalCameraLifecycleOwner? = null

    @Volatile
    private var previewSurfaceProvider: Preview.SurfaceProvider? = null

    private val byteArray = MutableLiveData<ByteArray>()
    private val legacyReader = LegacyCamera1Reader(context)
    private val combinedJpeg = MediatorLiveData<ByteArray>().apply {
        addSource(byteArray) { if (!useLegacyActive) value = it }
        addSource(legacyReader.getJpeg()) { if (useLegacyActive) value = it }
    }
    private val snapshotPending = AtomicBoolean(true)

    @Volatile
    private var useLegacyActive: Boolean = false

    @Volatile
    var mjpegStreamingActive: Boolean = false
        set(value) {
            field = value
            legacyReader.mjpegStreamingActive = value
        }

    @Volatile
    private var screenActive: Boolean = true

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var sessionId: Long = 0L

    @Volatile
    var lastFrameElapsedMs: Long = 0L
        private set

    fun isFrameStale(maxAgeMs: Long = 5000L): Boolean {
        if (useLegacyActive) return false
        val last = lastFrameElapsedMs
        return !running || last == 0L || (SystemClock.elapsedRealtime() - last) > maxAgeMs
    }

    private var lastMotionCheckMs: Long = 0L
    private var lastJpegEncodeMs: Long = 0L
    private var lastFaceCheckMs: Long = 0L
    private var lastQrCheckMs: Long = 0L

    private var lumaBuffer: IntArray = IntArray(0)
    private var lumaRowBytes: ByteArray = ByteArray(0)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    fun getJpeg(): LiveData<ByteArray> = combinedJpeg

    fun requestSnapshot() {
        snapshotPending.set(true)
        legacyReader.requestSnapshot()
    }

    fun setScreenActive(active: Boolean) {
        screenActive = active
        legacyReader.setScreenActive(active)
    }

    fun setPreviewSurfaceProvider(provider: Preview.SurfaceProvider?) {
        previewSurfaceProvider = provider
    }

    fun stopCamera() {
        Timber.d("stopCamera (legacy=$useLegacyActive)")
        running = false
        sessionId++
        lastFrameElapsedMs = 0L
        cameraCallback = null
        mainHandler.removeCallbacksAndMessages(null)
        legacyReader.stopCamera()

        val stopTask = Runnable {
            try {
                imageAnalysis?.clearAnalyzer()
                imageAnalysis = null
                previewUseCase = null
                cameraProvider?.unbindAll()
            } catch (e: Exception) {
                Timber.w(e, "Error unbinding CameraX")
            }
            try {
                lifecycleOwner?.moveToDestroyed()
                lifecycleOwner = null
            } catch (e: Exception) {
                Timber.w(e, "Error destroying camera lifecycle")
            }
            releaseDetectors()
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            stopTask.run()
        } else {
            mainHandler.post(stopTask)
        }
    }

    private fun releaseDetectors() {
        try {
            faceDetector?.release()
        } catch (_: Exception) {
        }
        faceDetector = null
        try {
            barcodeDetector?.release()
        } catch (_: Exception) {
        }
        barcodeDetector = null
        lumaMotionDetector = null
    }

    @SuppressLint("MissingPermission")
    fun startCamera(callback: CameraCallback, configuration: Configuration) {
        if (!configuration.cameraEnabled) {
            stopCamera()
            return
        }
        val wantLegacy = configuration.useLegacyCamera
        useLegacyActive = wantLegacy
        if (wantLegacy) {
            Timber.d("startCamera (Legacy Camera1)")
            // Stop CameraX side cleanly before starting Camera1
            running = false
            sessionId++
            mainHandler.removeCallbacksAndMessages(null)
            mainHandler.post {
                try {
                    imageAnalysis?.clearAnalyzer()
                    imageAnalysis = null
                    previewUseCase = null
                    cameraProvider?.unbindAll()
                    lifecycleOwner?.moveToDestroyed()
                    lifecycleOwner = null
                } catch (_: Exception) {
                }
                releaseDetectors()
                legacyReader.setScreenActive(screenActive)
                legacyReader.mjpegStreamingActive = mjpegStreamingActive
                legacyReader.startCamera(callback, configuration)
            }
            return
        }
        Timber.d("startCamera (CameraX)")
        legacyReader.stopCamera()
        val mySession = ++sessionId
        running = true
        cameraCallback = callback
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            if (mySession != sessionId || !running) return@post
            startCameraInternal(mySession, callback, configuration)
        }
    }

    fun startCameraPreview(callback: CameraCallback, configuration: Configuration, preview: CameraSourcePreview?) {
        if (configuration.useLegacyCamera) {
            Timber.d("startCameraPreview (Legacy Camera1)")
            useLegacyActive = true
            running = false
            sessionId++
            mainHandler.removeCallbacksAndMessages(null)
            mainHandler.post {
                try {
                    imageAnalysis?.clearAnalyzer()
                    imageAnalysis = null
                    previewUseCase = null
                    cameraProvider?.unbindAll()
                    lifecycleOwner?.moveToDestroyed()
                    lifecycleOwner = null
                } catch (_: Exception) {
                }
                releaseDetectors()
                legacyReader.startCameraPreview(callback, configuration, preview)
            }
            return
        }
        Timber.d("startCameraPreview (CameraX)")
        startCamera(callback, configuration)
    }

    fun startCameraPreviewSolo(callback: CameraCallback, configuration: Configuration, preview: CameraSourcePreview?) {
        if (configuration.useLegacyCamera) {
            Timber.d("startCameraPreviewSolo (Legacy Camera1)")
            useLegacyActive = true
            running = false
            sessionId++
            mainHandler.removeCallbacksAndMessages(null)
            mainHandler.post {
                try {
                    imageAnalysis?.clearAnalyzer()
                    imageAnalysis = null
                    previewUseCase = null
                    cameraProvider?.unbindAll()
                    lifecycleOwner?.moveToDestroyed()
                    lifecycleOwner = null
                } catch (_: Exception) {
                }
                releaseDetectors()
                legacyReader.startCameraPreviewSolo(callback, configuration, preview)
            }
            return
        }
        Timber.d("startCameraPreviewSolo (CameraX)")
        startCamera(callback, configuration)
    }

    private fun startCameraInternal(mySession: Long, callback: CameraCallback, configuration: Configuration) {
        if (mySession != sessionId || !running) return
        // Cleanly unbind any previous session without clearing callback yet
        try {
            imageAnalysis?.clearAnalyzer()
            cameraProvider?.unbindAll()
            lifecycleOwner?.moveToDestroyed()
            releaseDetectors()
        } catch (e: Exception) {
            Timber.w(e, "Error resetting previous CameraX session")
        }

        cameraCallback = callback
        running = true
        lastFrameElapsedMs = 0L
        snapshotPending.set(true)
        lastMotionCheckMs = 0L
        lastJpegEncodeMs = 0L
        lastFaceCheckMs = 0L
        lastQrCheckMs = 0L

        if (configuration.cameraMotionEnabled) {
            lumaMotionDetector = AggregateLumaMotionDetection().apply {
                setLeniency(configuration.cameraMotionLeniency)
            }
        }

        if (configuration.cameraFaceEnabled) {
            try {
                faceDetector = FaceDetector.Builder(context)
                    .setProminentFaceOnly(true)
                    .setTrackingEnabled(false)
                    .setMode(FaceDetector.FAST_MODE)
                    .setClassificationType(FaceDetector.NO_CLASSIFICATIONS)
                    .setLandmarkType(FaceDetector.ALL_LANDMARKS)
                    .build()
                if (faceDetector?.isOperational == false) {
                    cameraCallback?.onDetectorError()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to initialize FaceDetector")
                faceDetector = null
            }
        }

        if (configuration.cameraQRCodeEnabled) {
            try {
                barcodeDetector = BarcodeDetector.Builder(context)
                    .setBarcodeFormats(Barcode.QR_CODE)
                    .build()
            } catch (e: Exception) {
                Timber.e(e, "Failed to initialize BarcodeDetector")
                barcodeDetector = null
            }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (!running || mySession != sessionId) return@addListener
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val selector = resolveCameraSelector(provider, configuration.cameraId)
                val targetAnalysisSize = when (configuration.cameraResolution.trim().lowercase()) {
                    "320x240" -> Size(320, 240)
                    "1280x720" -> Size(1280, 720)
                    else -> Size(640, 480)
                }
                val analysisResolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            targetAnalysisSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val previewResolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysisBuilder = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                applyLowestSupportedFpsRange(analysisBuilder, configuration.cameraId)
                val analysis = analysisBuilder.build()

                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    processFrame(imageProxy, configuration)
                }
                imageAnalysis = analysis

                val owner = InternalCameraLifecycleOwner()
                owner.moveToResumed()
                lifecycleOwner = owner

                provider.unbindAll()
                val sp = previewSurfaceProvider
                if (sp != null) {
                    val preview = Preview.Builder()
                        .setResolutionSelector(previewResolutionSelector)
                        .build()
                        .also { it.setSurfaceProvider(sp) }
                    previewUseCase = preview
                    provider.bindToLifecycle(owner, selector, preview, analysis)
                } else {
                    previewUseCase = null
                    provider.bindToLifecycle(owner, selector, analysis)
                }
                Timber.i("CameraX started successfully (cameraId=${configuration.cameraId}, preview=${sp != null})")
            } catch (e: Exception) {
                Timber.e(e, "Failed to start CameraX")
                cameraCallback?.onCameraError()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun resolveCameraSelector(provider: ProcessCameraProvider, cameraId: Int): CameraSelector {
        val preferred = if (cameraId == 1) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val fallback = if (cameraId == 1) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        return when {
            provider.hasCamera(preferred) -> preferred
            provider.hasCamera(fallback) -> fallback
            else -> preferred
        }
    }

    private fun processFrame(imageProxy: ImageProxy, configuration: Configuration) {
        try {
            if (!running) return
            val now = SystemClock.elapsedRealtime()
            lastFrameElapsedMs = now
            val width = imageProxy.width
            val height = imageProxy.height
            val targetFps = configuration.cameraFPS.coerceIn(1f, 30f)
            val fpsIntervalMs = (1000f / targetFps).toLong().coerceAtLeast(33L)

            // 1. Direct Y-plane motion detection (zero NV21/JPEG conversion!)
            val motionDet = lumaMotionDetector
            if (configuration.cameraMotionEnabled && motionDet != null) {
                val motionIntervalMs = if (screenActive) fpsIntervalMs.coerceAtLeast(150L) else SCREEN_OFF_MOTION_INTERVAL_MS
                if (now - lastMotionCheckMs >= motionIntervalMs) {
                    lastMotionCheckMs = now
                    val luma = extractLumaIntArray(imageProxy)
                    var lumaSum = 0
                    var idx = 0
                    while (idx < luma.size) {
                        lumaSum += luma[idx]
                        idx += 4
                    }
                    lumaSum *= 4
                    if (lumaSum < configuration.cameraMotionMinLuma) {
                        cameraCallback?.onTooDark()
                    } else if (motionDet.detect(luma, width, height)) {
                        cameraCallback?.onMotionDetected()
                    }
                }
            }

            // Determine whether any consumer needs an NV21 buffer on this frame
            val needJpeg = configuration.httpMJPEGEnabled &&
                (mjpegStreamingActive || snapshotPending.get()) &&
                (now - lastJpegEncodeMs >= fpsIntervalMs)

            val needFace = configuration.cameraFaceEnabled &&
                faceDetector != null &&
                (now - lastFaceCheckMs >= if (screenActive) 250L else SCREEN_OFF_FACE_INTERVAL_MS)

            val needQr = configuration.cameraQRCodeEnabled &&
                barcodeDetector != null &&
                (now - lastQrCheckMs >= 300L)

            if (!needJpeg && !needFace && !needQr) return

            val nv21 = yuv420ToNv21(imageProxy)

            // 2. On-demand MJPEG encoding
            if (needJpeg) {
                lastJpegEncodeMs = now
                val rotation = ((imageProxy.imageInfo.rotationDegrees + configuration.cameraRotate.toInt()) % 360 + 360) % 360
                val jpeg = encodeNv21ToJpeg(nv21, width, height, rotation)
                jpeg?.let {
                    snapshotPending.set(false)
                    byteArray.postValue(it)
                }
            }

            // 3. Optional Face Detection (only when explicitly enabled)
            if (needFace) {
                lastFaceCheckMs = now
                try {
                    val frame = Frame.Builder()
                        .setImageData(ByteBuffer.wrap(nv21), width, height, ImageFormat.NV21)
                        .build()
                    val faces = faceDetector?.detect(frame)
                    if (faces != null && faces.size() > 0) {
                        val face = faces.valueAt(0)
                        val faceSizeOk = (face.width / width.toFloat()) * 100f > configuration.cameraFaceSize
                        val faceRotOk = if (configuration.cameraFaceRotation) face.eulerY > -12f && face.eulerY < 12f else true
                        if (faceSizeOk && faceRotOk) {
                            cameraCallback?.onFaceDetected()
                        }
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Face detection frame error")
                }
            }

            // 4. Optional QR Code Detection (only when explicitly enabled)
            if (needQr) {
                lastQrCheckMs = now
                try {
                    val frame = Frame.Builder()
                        .setImageData(ByteBuffer.wrap(nv21), width, height, ImageFormat.NV21)
                        .build()
                    val barcodes = barcodeDetector?.detect(frame)
                    if (barcodes != null && barcodes.size() > 0) {
                        val rawValue = barcodes.valueAt(0)?.rawValue
                        if (!rawValue.isNullOrEmpty()) {
                            cameraCallback?.onQRCode(rawValue)
                        }
                    }
                } catch (e: Exception) {
                    Timber.w(e, "QR detection frame error")
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "CameraX frame processing error")
        } finally {
            imageProxy.close()
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyLowestSupportedFpsRange(builder: ImageAnalysis.Builder, cameraId: Int) {
        try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            val targetFacing = if (cameraId == 1) {
                CameraCharacteristics.LENS_FACING_FRONT
            } else {
                CameraCharacteristics.LENS_FACING_BACK
            }
            val selectedId = manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.LENS_FACING) == targetFacing
            } ?: manager.cameraIdList.firstOrNull() ?: return

            val ranges: Array<Range<Int>>? = manager.getCameraCharacteristics(selectedId)
                .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            val best = ranges
                ?.filter { it.lower > 0 && it.upper > 0 }
                ?.minWithOrNull(compareBy<Range<Int>> { it.upper }.thenBy { it.lower })
            if (best != null) {
                Camera2Interop.Extender(builder)
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, best)
                Timber.i("CameraX hardware FPS capped to %s (camera=%s)", best.toString(), selectedId)
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to apply CameraX FPS range limit")
        }
    }

    private fun extractLumaIntArray(imageProxy: ImageProxy): IntArray {
        val width = imageProxy.width
        val height = imageProxy.height
        val total = width * height
        if (lumaBuffer.size != total) {
            lumaBuffer = IntArray(total)
        }
        val out = lumaBuffer
        val yPlane = imageProxy.planes[0]
        val yBuffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        var outIndex = 0
        if (pixelStride == 1) {
            if (lumaRowBytes.size < width) {
                lumaRowBytes = ByteArray(width)
            }
            val rowBuf = lumaRowBytes
            for (row in 0 until height) {
                yBuffer.position(row * rowStride)
                yBuffer.get(rowBuf, 0, width)
                for (col in 0 until width) {
                    out[outIndex++] = rowBuf[col].toInt() and 0xFF
                }
            }
        } else {
            for (row in 0 until height) {
                val rowOffset = row * rowStride
                for (col in 0 until width) {
                    out[outIndex++] = yBuffer.get(rowOffset + col * pixelStride).toInt() and 0xFF
                }
            }
        }
        return out
    }

    private fun yuv420ToNv21(imageProxy: ImageProxy): ByteArray {
        val width = imageProxy.width
        val height = imageProxy.height
        val ySize = width * height
        val uvSize = width * height / 2
        val nv21 = ByteArray(ySize + uvSize)

        val yPlane = imageProxy.planes[0]
        val uPlane = imageProxy.planes[1]
        val vPlane = imageProxy.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        var pos = 0
        if (yPixelStride == 1 && yRowStride == width) {
            yBuffer.rewind()
            yBuffer.get(nv21, 0, ySize)
            pos = ySize
        } else {
            for (row in 0 until height) {
                val rowStart = row * yRowStride
                for (col in 0 until width) {
                    nv21[pos++] = yBuffer.get(rowStart + col * yPixelStride)
                }
            }
        }

        val uRowStride = uPlane.rowStride
        val vRowStride = vPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vPixelStride = vPlane.pixelStride
        val chromaHeight = height / 2
        val chromaWidth = width / 2

        for (row in 0 until chromaHeight) {
            val vRowStart = row * vRowStride
            val uRowStart = row * uRowStride
            for (col in 0 until chromaWidth) {
                nv21[pos++] = vBuffer.get(vRowStart + col * vPixelStride)
                nv21[pos++] = uBuffer.get(uRowStart + col * uPixelStride)
            }
        }
        return nv21
    }

    private fun encodeNv21ToJpeg(nv21: ByteArray, width: Int, height: Int, rotationDegrees: Int): ByteArray? {
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val rawJpegStream = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, width, height), 80, rawJpegStream)
        val rawJpeg = rawJpegStream.toByteArray()

        if (rotationDegrees == 0) {
            return rawJpeg
        }
        val decoded = BitmapFactory.decodeByteArray(rawJpeg, 0, rawJpeg.size) ?: return rawJpeg
        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) {
            decoded.recycle()
        }
        val out = ByteArrayOutputStream()
        rotated.compress(Bitmap.CompressFormat.JPEG, 80, out)
        rotated.recycle()
        return out.toByteArray()
    }

    private class InternalCameraLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle
            get() = registry

        fun moveToResumed() {
            registry.currentState = Lifecycle.State.CREATED
            registry.currentState = Lifecycle.State.STARTED
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun moveToDestroyed() {
            if (registry.currentState != Lifecycle.State.DESTROYED) {
                registry.currentState = Lifecycle.State.DESTROYED
            }
        }
    }

    companion object {
        private const val SCREEN_OFF_MOTION_INTERVAL_MS = 1000L
        private const val SCREEN_OFF_FACE_INTERVAL_MS = 1000L
    }
}
