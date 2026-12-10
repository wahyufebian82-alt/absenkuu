package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.data.model.FaceLiveStatus
import com.example.data.model.NormalizedFaceRect
import com.example.ui.theme.StatusAbsentColor
import com.example.ui.theme.StatusPresentColor
import com.example.util.ExtractedFaceResult
import com.example.util.FaceRecognitionHelper
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

enum class CameraFacingKind {
    BACK,
    FRONT,
    EXTERNAL
}

data class CameraDeviceOption(
    val cameraId: String,
    val kind: CameraFacingKind,
    val label: String
)

object QrFeedbackHelper {
    fun triggerBeepAndVibrate(context: Context, errorTone: Boolean = false) {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            val durationMs = if (errorTone) 240 else 140
            tone.startTone(
                if (errorTone) ToneGenerator.TONE_SUP_ERROR else ToneGenerator.TONE_PROP_BEEP,
                durationMs
            )
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }, (durationMs + 140).toLong())
        } catch (_: Exception) {
        }
        try {
            val duration = if (errorTone) 200L else 90L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vib = context.getSystemService(Vibrator::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(duration)
                }
            }
        } catch (_: Exception) {
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun rememberAvailableCameras(context: Context): Pair<List<CameraDeviceOption>, () -> Unit> {
    var options by remember { mutableStateOf<List<CameraDeviceOption>>(emptyList()) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    val appContext = context.applicationContext

    DisposableEffect(appContext) {
        val camMgr = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val handler = Handler(Looper.getMainLooper())
        val callback = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                refreshTrigger++
            }

            override fun onCameraUnavailable(cameraId: String) {
                refreshTrigger++
            }
        }
        try {
            camMgr?.registerAvailabilityCallback(callback, handler)
        } catch (_: Exception) {
        }
        onDispose {
            try {
                camMgr?.unregisterAvailabilityCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(refreshTrigger) {
        val mainExec = ContextCompat.getMainExecutor(appContext)
        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            try {
                val provider = future.get()
                var backIdx = 0
                var frontIdx = 0
                var extIdx = 0
                val list = provider.availableCameraInfos.mapNotNull { info ->
                    try {
                        val c2 = Camera2CameraInfo.from(info)
                        val camId = c2.getCameraId()
                        val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                        val kind = when (facing) {
                            CameraCharacteristics.LENS_FACING_FRONT -> CameraFacingKind.FRONT
                            CameraCharacteristics.LENS_FACING_EXTERNAL -> CameraFacingKind.EXTERNAL
                            else -> CameraFacingKind.BACK
                        }
                        val label = when (kind) {
                            CameraFacingKind.BACK -> {
                                backIdx++
                                if (backIdx == 1) "Belakang" else "Belakang $backIdx"
                            }
                            CameraFacingKind.FRONT -> {
                                frontIdx++
                                if (frontIdx == 1) "Depan" else "Depan $frontIdx"
                            }
                            CameraFacingKind.EXTERNAL -> {
                                extIdx++
                                if (extIdx == 1) "USB Eksternal" else "USB Eksternal $extIdx"
                            }
                        }
                        CameraDeviceOption(cameraId = camId, kind = kind, label = label)
                    } catch (_: Exception) {
                        null
                    }
                }
                // Fallback direct CameraManager check in case external camera only reports via Camera2
                val camMgr = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                val extraExternal = camMgr?.cameraIdList?.mapNotNull { id ->
                    if (list.any { it.cameraId == id }) return@mapNotNull null
                    val chars = runCatching { camMgr.getCameraCharacteristics(id) }.getOrNull() ?: return@mapNotNull null
                    if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_EXTERNAL) {
                        extIdx++
                        CameraDeviceOption(
                            cameraId = id,
                            kind = CameraFacingKind.EXTERNAL,
                            label = if (extIdx == 1) "USB Eksternal" else "USB Eksternal $extIdx"
                        )
                    } else null
                }.orEmpty()
                options = list + extraExternal
            } catch (_: Exception) {
            }
        }, mainExec)
    }

    return options to { refreshTrigger++ }
}

@Composable
fun CameraDeviceSelectorRow(
    cameras: List<CameraDeviceOption>,
    selectedCameraId: String?,
    onSelectCamera: (CameraDeviceOption) -> Unit,
    onRefreshCameras: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            cameras.forEach { cam ->
                FilterChip(
                    selected = selectedCameraId == cam.cameraId,
                    onClick = { onSelectCamera(cam) },
                    leadingIcon = if (cam.kind == CameraFacingKind.EXTERNAL) {
                        {
                            Icon(
                                Icons.Default.Usb,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    label = { Text(cam.label, maxLines = 1) },
                    modifier = Modifier.testTag("camera_chip_${cam.cameraId}")
                )
            }
        }
        IconButton(
            onClick = onRefreshCameras,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("refresh_usb_camera_button")
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Deteksi ulang kamera HP / USB"
            )
        }
    }
}

object QrBitmapDecoder {
    private val zxingHints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
    )

    fun decodeBitmap(bitmap: Bitmap): String? {
        val scaled = scaleBitmapForDecode(bitmap, 1280)
        return try {
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val reader = QRCodeReader()

            val attempts = listOf(
                BinaryBitmap(HybridBinarizer(source)),
                BinaryBitmap(HybridBinarizer(source.invert())),
                BinaryBitmap(GlobalHistogramBinarizer(source)),
                BinaryBitmap(GlobalHistogramBinarizer(source.invert()))
            )
            for (bmp in attempts) {
                try {
                    val result = reader.decode(bmp, zxingHints)
                    val text = result?.text?.trim()
                    if (!text.isNullOrEmpty()) return text
                } catch (_: Exception) {
                } finally {
                    reader.reset()
                }
            }
            null
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    suspend fun decodeUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val bitmap = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        } ?: return@withContext null

        try {
            val zxingResult = decodeBitmap(bitmap)
            if (!zxingResult.isNullOrBlank()) return@withContext zxingResult

            // Fallback to MLKit on bitmap
            val opts = BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                .build()
            val scanner = BarcodeScanning.getClient(opts)
            try {
                suspendCancellableCoroutine { cont ->
                    scanner.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { list ->
                            val raw = list.firstOrNull()?.rawValue?.trim()
                            if (cont.isActive) cont.resume(raw)
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }
            } finally {
                scanner.close()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun scaleBitmapForDecode(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}

private class HybridQrImageAnalyzer(
    private val scanner: BarcodeScanner,
    private val qrOnly: Boolean,
    private val qrEnabled: Boolean,
    private val faceAnalysisEnabled: Boolean,
    private val liveStreamEnabled: Boolean,
    private val mirrorHorizontal: Boolean,
    private val onQrDetected: (String) -> Unit,
    private val onFaceAnalyzed: (FaceLiveStatus) -> Unit,
    private val onLiveFrameJpeg: (ByteArray) -> Unit,
    private val onLatestBitmap: (Bitmap) -> Unit,
    private val onErrorHint: (String?) -> Unit
) : ImageAnalysis.Analyzer {

    private val zxingQrReader = QRCodeReader()
    private val zxingMultiReader = MultiFormatReader()
    private val zxingHints = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )
    private var frameCounter = 0
    private var lastFaceAnalyzeMs = 0L
    private var lastStreamFrameMs = 0L

    @OptIn(androidx.camera.core.ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }
        frameCounter++
        val rotation = imageProxy.imageInfo.rotationDegrees

        try {
            if (qrEnabled) {
                var detected: String? = null
                var mlKitFailed = false
                val latch = CountDownLatch(1)

                val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                scanner.process(inputImage)
                    .addOnSuccessListener { barcodes ->
                        detected = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue?.trim()
                        if (detected != null) {
                            onErrorHint(null)
                        }
                        latch.countDown()
                    }
                    .addOnFailureListener { err ->
                        mlKitFailed = true
                        Log.w("HybridQrAnalyzer", "MLKit scan failed, using ZXing fallback", err)
                        latch.countDown()
                    }

                latch.await(450L, TimeUnit.MILLISECONDS)

                if (detected.isNullOrBlank()) {
                    detected = decodeYPlaneWithZxing(imageProxy, tryInverted = (frameCounter % 2 == 0))
                    if (mlKitFailed && detected == null) {
                        onErrorHint("Scanner offline aktif — posisikan QR tepat di dalam bingkai.")
                    } else if (detected != null) {
                        onErrorHint(null)
                    }
                }

                if (!detected.isNullOrBlank()) {
                    onQrDetected(detected!!)
                }
            }

            val now = System.currentTimeMillis()
            val needFace = faceAnalysisEnabled && (now - lastFaceAnalyzeMs >= 160L)
            val needStream = liveStreamEnabled && (now - lastStreamFrameMs >= 550L)

            if (needFace || needStream) {
                // Keep extracted face & stream frames unmirrored for consistent template matching
                // across Front, Back, External USB cameras, and Gallery photos.
                val bmp = FaceRecognitionHelper.imageProxyToUprightBitmap(
                    imageProxy = imageProxy,
                    mirrorHorizontal = false,
                    maxDimension = 540
                )
                if (bmp != null) {
                    try {
                        if (needFace) {
                            lastFaceAnalyzeMs = now
                            val rawStatus = FaceRecognitionHelper.analyzeCameraFrame(bmp)
                            val uiStatus = if (mirrorHorizontal && rawStatus.boundingBox != null) {
                                val box = rawStatus.boundingBox
                                rawStatus.copy(
                                    boundingBox = NormalizedFaceRect(
                                        left = (1f - box.right).coerceIn(0f, 1f),
                                        top = box.top,
                                        right = (1f - box.left).coerceIn(0f, 1f),
                                        bottom = box.bottom
                                    ),
                                    streamBoundingBox = box
                                )
                            } else {
                                rawStatus.copy(streamBoundingBox = rawStatus.boundingBox)
                            }
                            onFaceAnalyzed(uiStatus)
                            val copyBmp = bmp.copy(Bitmap.Config.ARGB_8888, false)
                            if (copyBmp != null) onLatestBitmap(copyBmp)
                        }
                        if (needStream) {
                            lastStreamFrameMs = now
                            val jpeg = FaceRecognitionHelper.bitmapToJpegBytes(bmp, quality = 56)
                            if (jpeg.isNotEmpty()) {
                                onLiveFrameJpeg(jpeg)
                            }
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w("HybridQrAnalyzer", "Analyzer frame error", t)
        } finally {
            imageProxy.close()
        }
    }

    private fun decodeYPlaneWithZxing(imageProxy: ImageProxy, tryInverted: Boolean): String? {
        val yPlane = imageProxy.planes.firstOrNull() ?: return null
        val width = imageProxy.width
        val height = imageProxy.height
        if (width <= 0 || height <= 0) return null

        val yBuffer = yPlane.buffer
        val rowStride = yPlane.rowStride
        val pixelStride = yPlane.pixelStride
        val yBytes = ByteArray(width * height)

        yBuffer.rewind()
        if (pixelStride == 1 && rowStride == width) {
            val avail = minOf(yBuffer.remaining(), yBytes.size)
            yBuffer.get(yBytes, 0, avail)
        } else {
            val rowData = ByteArray(rowStride)
            for (r in 0 until height) {
                val rowStart = r * rowStride
                if (rowStart >= yBuffer.limit()) break
                yBuffer.position(rowStart)
                val toRead = minOf(rowStride, yBuffer.remaining())
                yBuffer.get(rowData, 0, toRead)
                if (pixelStride == 1) {
                    System.arraycopy(rowData, 0, yBytes, r * width, minOf(width, toRead))
                } else {
                    for (c in 0 until width) {
                        val idx = c * pixelStride
                        if (idx < toRead) yBytes[r * width + c] = rowData[idx]
                    }
                }
            }
        }

        val source = PlanarYUVLuminanceSource(yBytes, width, height, 0, 0, width, height, false)
        val candidates = buildList {
            add(BinaryBitmap(HybridBinarizer(source)))
            if (tryInverted) {
                add(BinaryBitmap(HybridBinarizer(source.invert())))
            }
        }
        for (bmp in candidates) {
            try {
                val res = if (qrOnly) {
                    zxingQrReader.decode(bmp, zxingHints)
                } else {
                    zxingMultiReader.decode(bmp, zxingHints)
                }
                val txt = res?.text?.trim()
                if (!txt.isNullOrEmpty()) return txt
            } catch (_: Exception) {
            } finally {
                if (qrOnly) zxingQrReader.reset() else zxingMultiReader.reset()
            }
        }
        return null
    }
}

@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun HybridQrCameraPreview(
    lifecycleOwner: LifecycleOwner,
    useFrontCamera: Boolean = false,
    selectedCameraId: String? = null,
    torchEnabled: Boolean = false,
    qrOnly: Boolean = true,
    qrEnabled: Boolean = true,
    faceAnalysisEnabled: Boolean = false,
    liveStreamEnabled: Boolean = false,
    onQrDetected: (String) -> Unit,
    onFaceAnalyzed: (FaceLiveStatus) -> Unit = {},
    onLiveFrameJpeg: (ByteArray) -> Unit = {},
    onLatestFrameBitmap: (Bitmap) -> Unit = {},
    onCameraStatusMessage: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val latestOnQrDetected by rememberUpdatedState(onQrDetected)
    val latestOnFaceAnalyzed by rememberUpdatedState(onFaceAnalyzed)
    val latestOnLiveFrameJpeg by rememberUpdatedState(onLiveFrameJpeg)
    val latestOnBitmap by rememberUpdatedState(onLatestFrameBitmap)
    val latestOnStatus by rememberUpdatedState(onCameraStatusMessage)

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val barcodeScanner = remember(qrOnly) {
        val opts = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(if (qrOnly) Barcode.FORMAT_QR_CODE else Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(opts)
    }

    // Bind camera & hybrid analyzer whenever camera selection or analysis flags change
    DisposableEffect(
        lifecycleOwner,
        useFrontCamera,
        selectedCameraId,
        qrOnly,
        qrEnabled,
        faceAnalysisEnabled,
        liveStreamEnabled
    ) {
        var disposed = false
        var localProvider: ProcessCameraProvider? = null
        val providerFuture = ProcessCameraProvider.getInstance(context)

        providerFuture.addListener(
            {
                if (disposed) return@addListener
                try {
                    val cameraProvider = providerFuture.get()
                    localProvider = cameraProvider

                    val preview = Preview.Builder()
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    val selector: CameraSelector = if (!selectedCameraId.isNullOrBlank()) {
                        CameraSelector.Builder()
                            .addCameraFilter { infos ->
                                val exact = infos.filter { info ->
                                    runCatching { Camera2CameraInfo.from(info).getCameraId() == selectedCameraId }
                                        .getOrDefault(false)
                                }
                                exact.ifEmpty { infos.take(1) }
                            }
                            .build()
                    } else if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }

                    // Determine if chosen camera is front-facing so face crop isn't inverted
                    val isFrontSelected = if (!selectedCameraId.isNullOrBlank()) {
                        cameraProvider.availableCameraInfos.firstOrNull { info ->
                            runCatching { Camera2CameraInfo.from(info).getCameraId() == selectedCameraId }
                                .getOrDefault(false)
                        }?.let { info ->
                            runCatching {
                                Camera2CameraInfo.from(info)
                                    .getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ==
                                    CameraCharacteristics.LENS_FACING_FRONT
                            }.getOrDefault(false)
                        } ?: useFrontCamera
                    } else {
                        useFrontCamera
                    }

                    imageAnalysis.setAnalyzer(
                        analyzerExecutor,
                        HybridQrImageAnalyzer(
                            scanner = barcodeScanner,
                            qrOnly = qrOnly,
                            qrEnabled = qrEnabled,
                            faceAnalysisEnabled = faceAnalysisEnabled,
                            liveStreamEnabled = liveStreamEnabled,
                            mirrorHorizontal = isFrontSelected,
                            onQrDetected = { raw ->
                                mainExecutor.execute { latestOnQrDetected(raw) }
                            },
                            onFaceAnalyzed = { status ->
                                mainExecutor.execute { latestOnFaceAnalyzed(status) }
                            },
                            onLiveFrameJpeg = { jpeg ->
                                latestOnLiveFrameJpeg(jpeg)
                            },
                            onLatestBitmap = { bmp ->
                                mainExecutor.execute { latestOnBitmap(bmp) }
                            },
                            onErrorHint = { hint ->
                                mainExecutor.execute { latestOnStatus(hint) }
                            }
                        )
                    )

                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageAnalysis
                    )
                    boundCamera = camera

                    // Tap-to-focus on PreviewView (safe for USB external cameras without AF)
                    previewView.setOnTouchListener { v, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            try {
                                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                    .build()
                                camera.cameraControl.startFocusAndMetering(action)
                            } catch (_: Exception) {
                            }
                            v.performClick()
                        }
                        true
                    }
                    latestOnStatus(null)
                } catch (e: Exception) {
                    Log.e("HybridQrCamera", "Failed to bind CameraX", e)
                    latestOnStatus("Kamera tidak dapat dibuka: ${e.localizedMessage ?: "cek izin / sambungan USB"}")
                }
            },
            mainExecutor
        )

        onDispose {
            disposed = true
            try {
                localProvider?.unbindAll()
            } catch (_: Exception) {
            }
            boundCamera = null
        }
    }

    DisposableEffect(barcodeScanner) {
        onDispose {
            try {
                barcodeScanner.close()
            } catch (_: Exception) {
            }
            analyzerExecutor.shutdown()
        }
    }

    // Apply torch cleanly (only if hardware camera has flash unit)
    LaunchedEffect(boundCamera, torchEnabled, useFrontCamera, selectedCameraId) {
        try {
            val cam = boundCamera ?: return@LaunchedEffect
            if (cam.cameraInfo.hasFlashUnit()) {
                cam.cameraControl.enableTorch(torchEnabled)
            }
        } catch (_: Exception) {
        }
    }

    // Gentle periodic center autofocus when QR scanning is active
    LaunchedEffect(boundCamera, previewView, qrEnabled) {
        if (!qrEnabled) return@LaunchedEffect
        val camera = boundCamera ?: return@LaunchedEffect
        while (true) {
            delay(2500L)
            try {
                if (previewView.width > 0 && previewView.height > 0) {
                    val centerPoint = previewView.meteringPointFactory.createPoint(
                        previewView.width / 2f,
                        previewView.height / 2f
                    )
                    val action = FocusMeteringAction.Builder(centerPoint, FocusMeteringAction.FLAG_AF)
                        .setAutoCancelDuration(2, TimeUnit.SECONDS)
                        .build()
                    camera.cameraControl.startFocusAndMetering(action)
                }
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier.fillMaxSize()
    )
}

@Composable
fun FaceCameraCaptureDialog(
    studentName: String,
    onCaptured: (ExtractedFaceResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val (cameras, refreshCameras) = rememberAvailableCameras(context)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var selectedCameraId by remember { mutableStateOf<String?>(null) }
    var liveStatus by remember { mutableStateOf(FaceLiveStatus()) }
    var latestBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cameras) {
        if (cameras.isNotEmpty() && (selectedCameraId == null || cameras.none { it.cameraId == selectedCameraId })) {
            selectedCameraId = (
                cameras.firstOrNull { it.kind == CameraFacingKind.EXTERNAL }
                    ?: cameras.firstOrNull { it.kind == CameraFacingKind.FRONT }
                    ?: cameras.firstOrNull()
                )?.cameraId
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            latestBitmap = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rekam Wajah Face ID",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = studentName.ifBlank { "Siswa Baru" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = refreshCameras) {
                        Icon(Icons.Default.Refresh, contentDescription = "Deteksi Kamera USB")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                if (cameras.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        cameras.forEach { cam ->
                            FilterChip(
                                selected = selectedCameraId == cam.cameraId,
                                onClick = { selectedCameraId = cam.cameraId },
                                leadingIcon = if (cam.kind == CameraFacingKind.EXTERNAL) {
                                    {
                                        Icon(
                                            Icons.Default.Usb,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(cam.label, maxLines = 1) }
                            )
                        }
                    }
                }

                if (!hasCameraPermission) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Izin kamera diperlukan untuk merekam wajah siswa.",
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Izinkan Kamera")
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                    ) {
                        HybridQrCameraPreview(
                            lifecycleOwner = lifecycleOwner,
                            selectedCameraId = selectedCameraId,
                            qrEnabled = false,
                            faceAnalysisEnabled = true,
                            liveStreamEnabled = false,
                            onQrDetected = {},
                            onFaceAnalyzed = { liveStatus = it },
                            onLatestFrameBitmap = { newBmp ->
                                latestBitmap = newBmp
                            },
                            onCameraStatusMessage = { statusError = it },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Live bounding box overlay
                        val box = liveStatus.boundingBox
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (box != null && liveStatus.faceDetected) {
                                val l = box.left * size.width
                                val t = box.top * size.height
                                val w = (box.right - box.left) * size.width
                                val h = (box.bottom - box.top) * size.height
                                drawRoundRect(
                                    color = StatusPresentColor,
                                    topLeft = Offset(l, t),
                                    size = androidx.compose.ui.geometry.Size(w, h),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f),
                                    style = Stroke(width = 6f)
                                )
                            }
                        }

                        Surface(
                            color = if (liveStatus.faceDetected) {
                                StatusPresentColor.copy(alpha = 0.88f)
                            } else {
                                Color.Black.copy(alpha = 0.65f)
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Face,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = statusError ?: liveStatus.statusText,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (!statusError.isNullOrBlank()) {
                    Text(
                        text = statusError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAbsentColor
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        enabled = hasCameraPermission && liveStatus.faceDetected && latestBitmap != null,
                        onClick = {
                            val bmp = latestBitmap ?: return@Button
                            val extracted = FaceRecognitionHelper.extractFaceFromBitmap(bmp, tryRotationsIfNeeded = true)
                            if (extracted.faceDetected) {
                                onCaptured(extracted)
                            } else if (liveStatus.faceDetected && liveStatus.template.isNotBlank()) {
                                val thumbB64 = try {
                                    val box = liveStatus.boundingBox
                                    val cropped = if (box != null) {
                                        val l = (box.left * bmp.width).toInt().coerceIn(0, bmp.width - 2)
                                        val t = (box.top * bmp.height).toInt().coerceIn(0, bmp.height - 2)
                                        val r = (box.right * bmp.width).toInt().coerceIn(l + 2, bmp.width)
                                        val b = (box.bottom * bmp.height).toInt().coerceIn(t + 2, bmp.height)
                                        Bitmap.createBitmap(bmp, l, t, r - l, b - t)
                                    } else {
                                        bmp
                                    }
                                    val scaled = Bitmap.createScaledBitmap(cropped, 96, 96, true)
                                    try {
                                        android.util.Base64.encodeToString(
                                            FaceRecognitionHelper.bitmapToJpegBytes(scaled, 76),
                                            android.util.Base64.NO_WRAP
                                        )
                                    } finally {
                                        scaled.recycle()
                                        if (cropped !== bmp) cropped.recycle()
                                    }
                                } catch (_: Exception) {
                                    ""
                                }
                                onCaptured(
                                    ExtractedFaceResult(
                                        faceDetected = true,
                                        template = liveStatus.template,
                                        thumbnailBase64 = thumbB64,
                                        confidence = liveStatus.confidence,
                                        boundingBox = liveStatus.boundingBox,
                                        message = "Wajah berhasil dipetakan"
                                    )
                                )
                            } else {
                                statusError = extracted.message
                            }
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("capture_student_face_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan Wajah Ini")
                    }
                }
            }
        }
    }
}
