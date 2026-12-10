package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.PointF
import android.media.FaceDetector
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.camera.core.ImageProxy
import com.example.data.model.FaceLiveStatus
import com.example.data.model.NormalizedFaceRect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class ExtractedFaceResult(
    val faceDetected: Boolean,
    val template: String,
    val thumbnailBase64: String,
    val confidence: Float,
    val boundingBox: NormalizedFaceRect?,
    val message: String
)

/**
 * High-sensitivity on-device Face ID detector, aligner, descriptor extractor & matcher.
 * Uses ML Kit on-device neural Face Detection as primary detector (handles tilted heads,
 * varied indoor/outdoor lighting, backlight, glasses, and distant faces) with a dual-pass
 * contrast-boosted Android native [FaceDetector] fallback (minimum 30% confidence).
 */
object FaceRecognitionHelper {

    private const val GRID_SIZE = 24
    private const val POOL_SIZE = 8
    private const val DESCRIPTOR_LENGTH = POOL_SIZE * POOL_SIZE * 3 // 192 floats
    private const val TEMPLATE_PREFIX = "v1:"

    const val MIN_FACE_CONFIDENCE = 0.30f
    const val MIN_FACE_THRESHOLD_PERCENT = 30
    const val MAX_FACE_THRESHOLD_PERCENT = 95

    private val mlKitDetector by lazy {
        runCatching {
            val opts = FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.06f)
                .enableTracking()
                .build()
            FaceDetection.getClient(opts)
        }.getOrNull()
    }

    /**
     * Pure Kotlin math: builds a 192-element L2-normalized descriptor from a 24x24 grayscale
     * face grid (normalized intensity + horizontal gradient + vertical gradient).
     */
    fun buildDescriptorFromLumaGrid(luma24x24: FloatArray): FloatArray {
        require(luma24x24.size == GRID_SIZE * GRID_SIZE) {
            "Expected ${GRID_SIZE * GRID_SIZE} pixels"
        }
        // Zero-mean unit-variance lighting normalization
        var mean = 0f
        for (v in luma24x24) mean += v
        mean /= luma24x24.size.toFloat()

        var variance = 0f
        for (v in luma24x24) {
            val d = v - mean
            variance += d * d
        }
        val std = sqrt(variance / luma24x24.size.toFloat()).coerceAtLeast(1e-3f)
        val norm = FloatArray(luma24x24.size) { i -> (luma24x24[i] - mean) / std }

        val desc = FloatArray(DESCRIPTOR_LENGTH)
        val cell = GRID_SIZE / POOL_SIZE // 3
        var outIdx = 0

        // 1) 8x8 pooled local normalized brightness
        for (py in 0 until POOL_SIZE) {
            for (px in 0 until POOL_SIZE) {
                var sum = 0f
                for (dy in 0 until cell) {
                    val y = py * cell + dy
                    for (dx in 0 until cell) {
                        val x = px * cell + dx
                        sum += norm[y * GRID_SIZE + x]
                    }
                }
                desc[outIdx++] = (sum / (cell * cell)) * 0.75f
            }
        }

        // 2) 8x8 pooled horizontal edge gradients (eyes/bridge/mouth contours)
        for (py in 0 until POOL_SIZE) {
            for (px in 0 until POOL_SIZE) {
                var sumGx = 0f
                for (dy in 0 until cell) {
                    val y = py * cell + dy
                    for (dx in 0 until cell) {
                        val x = px * cell + dx
                        val left = norm[y * GRID_SIZE + max(0, x - 1)]
                        val right = norm[y * GRID_SIZE + min(GRID_SIZE - 1, x + 1)]
                        sumGx += (right - left)
                    }
                }
                desc[outIdx++] = sumGx / (cell * cell)
            }
        }

        // 3) 8x8 pooled vertical edge gradients (brow/nose/lip proportions)
        for (py in 0 until POOL_SIZE) {
            for (px in 0 until POOL_SIZE) {
                var sumGy = 0f
                for (dy in 0 until cell) {
                    val y = py * cell + dy
                    for (dx in 0 until cell) {
                        val x = px * cell + dx
                        val up = norm[max(0, y - 1) * GRID_SIZE + x]
                        val down = norm[min(GRID_SIZE - 1, y + 1) * GRID_SIZE + x]
                        sumGy += (down - up)
                    }
                }
                desc[outIdx++] = sumGy / (cell * cell)
            }
        }

        // L2 normalize
        var magSq = 0f
        for (v in desc) magSq += v * v
        val mag = sqrt(magSq).coerceAtLeast(1e-6f)
        for (i in desc.indices) {
            desc[i] /= mag
        }
        return desc
    }

    fun serializeDescriptor(vector: FloatArray): String {
        val sb = StringBuilder(TEMPLATE_PREFIX)
        vector.forEachIndexed { idx, v ->
            if (idx > 0) sb.append(',')
            sb.append(String.format(Locale.US, "%.4f", v))
        }
        return sb.toString()
    }

    fun parseDescriptor(template: String): FloatArray? {
        val clean = template.trim()
        if (!clean.startsWith(TEMPLATE_PREFIX)) return null
        val parts = clean.removePrefix(TEMPLATE_PREFIX).split(',')
        if (parts.size != DESCRIPTOR_LENGTH) return null
        val arr = FloatArray(DESCRIPTOR_LENGTH)
        for (i in parts.indices) {
            val v = parts[i].toFloatOrNull() ?: return null
            arr[i] = v
        }
        return arr
    }

    /**
     * Compares two serialized face templates and returns a 0..100 match confidence score.
     */
    fun compareTemplates(templateA: String, templateB: String): Int {
        val a = parseDescriptor(templateA) ?: return 0
        val b = parseDescriptor(templateB) ?: return 0
        return compareDescriptors(a, b)
    }

    /**
     * Compares live camera face template against an enrolled student template,
     * transparently handling horizontally mirrored selfie photos stored from gallery.
     */
    fun compareLiveWithEnrolled(enrolledTemplate: String, liveTemplate: String): Int {
        val a = parseDescriptor(enrolledTemplate) ?: return 0
        val b = parseDescriptor(liveTemplate) ?: return 0
        val direct = compareDescriptors(a, b)
        val mirrored = (compareDescriptors(mirrorDescriptorHorizontally(a), b) * 0.98f).toInt()
        return max(direct, mirrored)
    }

    fun mirrorDescriptorHorizontally(vector: FloatArray): FloatArray {
        if (vector.size != DESCRIPTOR_LENGTH) return vector.copyOf()
        val out = FloatArray(DESCRIPTOR_LENGTH)
        val planeSize = POOL_SIZE * POOL_SIZE
        for (py in 0 until POOL_SIZE) {
            for (px in 0 until POOL_SIZE) {
                val srcIdx = py * POOL_SIZE + px
                val dstIdx = py * POOL_SIZE + (POOL_SIZE - 1 - px)
                out[dstIdx] = vector[srcIdx]
                out[planeSize + dstIdx] = -vector[planeSize + srcIdx]
                out[planeSize * 2 + dstIdx] = vector[planeSize * 2 + srcIdx]
            }
        }
        return out
    }

    private fun compareDescriptors(a: FloatArray, b: FloatArray): Int {
        var dot = 0f
        var normA = 0f
        var normB = 0f
        var distSq = 0f
        for (i in a.indices) {
            val va = a[i]
            val vb = b[i]
            dot += va * vb
            normA += va * va
            normB += vb * vb
            val diff = va - vb
            distSq += diff * diff
        }
        val denom = sqrt(normA * normB).coerceAtLeast(1e-6f)
        val cosine = (dot / denom).coerceIn(-1f, 1f)
        val euclid = sqrt(distSq)
        val cosineScore = ((cosine + 0.1f) / 1.1f).coerceIn(0f, 1f)
        val distScore = (1f - (euclid / 1.85f)).coerceIn(0f, 1f)
        val blended = (cosineScore * 0.72f + distScore * 0.28f) * 100f
        return blended.toInt().coerceIn(0, 100)
    }

    fun extractFaceFromBitmap(
        source: Bitmap,
        tryRotationsIfNeeded: Boolean = false
    ): ExtractedFaceResult {
        val orientations = if (tryRotationsIfNeeded) intArrayOf(0, 90, 270, 180) else intArrayOf(0)
        for (deg in orientations) {
            val oriented = if (deg == 0) source else rotateBitmap(source, deg)
            try {
                val res = detectAndExtractSingle(oriented)
                if (res.faceDetected) return res
            } finally {
                if (oriented !== source) oriented.recycle()
            }
        }
        return ExtractedFaceResult(
            faceDetected = false,
            template = "",
            thumbnailBase64 = "",
            confidence = 0f,
            boundingBox = null,
            message = "Wajah tidak terdeteksi. Pastikan wajah menghadap kamera dengan cahaya cukup."
        )
    }

    fun analyzeCameraFrame(bitmap: Bitmap): FaceLiveStatus {
        val result = detectAndExtractSingle(bitmap)
        val now = System.currentTimeMillis()
        return if (result.faceDetected) {
            FaceLiveStatus(
                faceDetected = true,
                template = result.template,
                confidence = result.confidence,
                boundingBox = result.boundingBox,
                updatedAtMs = now,
                statusText = "Wajah terdeteksi (${(result.confidence * 100).toInt()}%)"
            )
        } else {
            FaceLiveStatus(
                faceDetected = false,
                template = "",
                confidence = 0f,
                boundingBox = null,
                updatedAtMs = now,
                statusText = "Arahkan wajah ke kamera..."
            )
        }
    }

    private fun detectAndExtractSingle(source: Bitmap): ExtractedFaceResult {
        val maxDim = 540
        val scale = if (max(source.width, source.height) > maxDim) {
            maxDim.toFloat() / max(source.width, source.height).toFloat()
        } else {
            1f
        }
        var targetW = (source.width * scale).toInt().coerceAtLeast(64)
        if (targetW % 2 != 0) targetW -= 1 // FaceDetector requires even width
        val targetH = (source.height * scale).toInt().coerceAtLeast(64)

        val workBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        Canvas(workBmp).drawBitmap(
            source,
            android.graphics.Rect(0, 0, source.width, source.height),
            android.graphics.Rect(0, 0, targetW, targetH),
            null
        )

        try {
            // 1) Primary high-sensitivity ML Kit Face Detection (tilted/glasses/backlit/far faces)
            detectWithMlKit(workBmp, targetW, targetH)?.let { return it }

            // 2) Fallback pass A: Native FaceDetector on raw RGB_565 (min confidence 30%)
            val rgb565 = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.RGB_565)
            try {
                Canvas(rgb565).drawBitmap(workBmp, 0f, 0f, null)
                detectWithNativeFaceDetector(rgb565, workBmp, targetW, targetH)?.let { return it }

                // 3) Fallback pass B: Adaptive contrast + gamma boost for dim/backlit scenes
                val boosted = createContrastBoostedRgb565(rgb565)
                try {
                    detectWithNativeFaceDetector(boosted, workBmp, targetW, targetH)?.let { return it }
                } finally {
                    boosted.recycle()
                }
            } finally {
                rgb565.recycle()
            }

            return ExtractedFaceResult(
                faceDetected = false,
                template = "",
                thumbnailBase64 = "",
                confidence = 0f,
                boundingBox = null,
                message = "Wajah tidak terdeteksi dengan jelas."
            )
        } finally {
            workBmp.recycle()
        }
    }

    private fun detectWithMlKit(
        workBmp: Bitmap,
        targetW: Int,
        targetH: Int
    ): ExtractedFaceResult? {
        val detector = mlKitDetector ?: return null
        val faces: List<Face> = runCatching {
            val image = InputImage.fromBitmap(workBmp, 0)
            Tasks.await(detector.process(image), 360L, TimeUnit.MILLISECONDS)
        }.getOrNull() ?: return null

        if (faces.isEmpty()) return null

        var bestFace: Face? = null
        var bestRank = -1f
        for (face in faces) {
            val box = face.boundingBox
            val area = max(1, box.width()) * max(1, box.height())
            val yawPenalty = (abs(face.headEulerAngleY) / 90f).coerceIn(0f, 0.45f)
            val rank = area.toFloat() * (1f - yawPenalty * 0.5f)
            if (rank > bestRank) {
                bestRank = rank
                bestFace = face
            }
        }
        val face = bestFace ?: return null

        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position

        var cropLeft: Int
        var cropTop: Int
        var cropRight: Int
        var cropBottom: Int
        var rollDeg = face.headEulerAngleZ

        if (leftEye != null && rightEye != null) {
            val (e1, e2) = if (leftEye.x <= rightEye.x) leftEye to rightEye else rightEye to leftEye
            val dx = e2.x - e1.x
            val dy = e2.y - e1.y
            val eyeDist = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(8f)
            val midX = (e1.x + e2.x) * 0.5f
            val midY = (e1.y + e2.y) * 0.5f
            rollDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

            cropLeft = (midX - eyeDist * 1.05f).toInt().coerceIn(0, targetW - 2)
            cropRight = (midX + eyeDist * 1.05f).toInt().coerceIn(cropLeft + 2, targetW)
            cropTop = (midY - eyeDist * 0.85f).toInt().coerceIn(0, targetH - 2)
            cropBottom = (midY + eyeDist * 1.65f).toInt().coerceIn(cropTop + 2, targetH)
        } else {
            val box = face.boundingBox
            val bw = box.width().toFloat().coerceAtLeast(16f)
            val bh = box.height().toFloat().coerceAtLeast(16f)
            cropLeft = (box.left + bw * 0.12f).toInt().coerceIn(0, targetW - 2)
            cropRight = (box.right - bw * 0.12f).toInt().coerceIn(cropLeft + 2, targetW)
            cropTop = (box.top + bh * 0.14f).toInt().coerceIn(0, targetH - 2)
            cropBottom = (box.bottom - bh * 0.04f).toInt().coerceIn(cropTop + 2, targetH)
        }

        val frameArea = (targetW * targetH).toFloat().coerceAtLeast(1f)
        val faceArea = ((cropRight - cropLeft) * (cropBottom - cropTop)).toFloat()
        val areaRatio = (faceArea / frameArea).coerceIn(0f, 1f)
        val landmarkBonus = if (leftEye != null && rightEye != null) 0.16f else 0.04f
        val anglePenalty = ((abs(face.headEulerAngleY) + abs(face.headEulerAngleX)) * 0.0025f).coerceIn(0f, 0.28f)
        val confidence = (0.58f + min(0.24f, areaRatio * 2.4f) + landmarkBonus - anglePenalty)
            .coerceIn(MIN_FACE_CONFIDENCE, 0.99f)

        return extractDescriptorAndThumb(
            sourceBmp = workBmp,
            left = cropLeft,
            top = cropTop,
            right = cropRight,
            bottom = cropBottom,
            targetW = targetW,
            targetH = targetH,
            confidence = confidence,
            uprightCorrectionDeg = if (abs(rollDeg) in 6f..38f) -rollDeg else 0f
        )
    }

    private fun detectWithNativeFaceDetector(
        detectionRgb565: Bitmap,
        cropSource: Bitmap,
        targetW: Int,
        targetH: Int
    ): ExtractedFaceResult? {
        val detector = FaceDetector(targetW, targetH, 3)
        val faces = arrayOfNulls<FaceDetector.Face>(3)
        val count = detector.findFaces(detectionRgb565, faces)

        var bestFace: FaceDetector.Face? = null
        var bestScore = 0f
        for (i in 0 until count) {
            val f = faces[i] ?: continue
            val conf = f.confidence()
            val eyeDist = f.eyesDistance()
            val score = conf * eyeDist
            if (conf >= MIN_FACE_CONFIDENCE && eyeDist >= 8f && score > bestScore) {
                bestScore = score
                bestFace = f
            }
        }
        val face = bestFace ?: return null

        val mid = PointF()
        face.getMidPoint(mid)
        val eyeDist = face.eyesDistance()

        val left = (mid.x - eyeDist * 1.05f).toInt().coerceIn(0, targetW - 2)
        val right = (mid.x + eyeDist * 1.05f).toInt().coerceIn(left + 2, targetW)
        val top = (mid.y - eyeDist * 0.85f).toInt().coerceIn(0, targetH - 2)
        val bottom = (mid.y + eyeDist * 1.65f).toInt().coerceIn(top + 2, targetH)

        return extractDescriptorAndThumb(
            sourceBmp = cropSource,
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            targetW = targetW,
            targetH = targetH,
            confidence = face.confidence().coerceIn(MIN_FACE_CONFIDENCE, 0.99f),
            uprightCorrectionDeg = 0f
        )
    }

    private fun extractDescriptorAndThumb(
        sourceBmp: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        targetW: Int,
        targetH: Int,
        confidence: Float,
        uprightCorrectionDeg: Float
    ): ExtractedFaceResult {
        val cropW = (right - left).coerceAtLeast(16)
        val cropH = (bottom - top).coerceAtLeast(16)
        val rawCrop = Bitmap.createBitmap(sourceBmp, left, top, cropW, cropH)
        val alignedCrop = if (abs(uprightCorrectionDeg) >= 6f) {
            val m = Matrix().apply { postRotate(uprightCorrectionDeg) }
            runCatching {
                Bitmap.createBitmap(rawCrop, 0, 0, rawCrop.width, rawCrop.height, m, true)
            }.getOrNull()
        } else {
            null
        }
        val crop = alignedCrop ?: rawCrop
        try {
            // 24x24 grayscale grid for descriptor
            val gridBmp = Bitmap.createScaledBitmap(crop, GRID_SIZE, GRID_SIZE, true)
            val luma = FloatArray(GRID_SIZE * GRID_SIZE)
            try {
                val pixels = IntArray(GRID_SIZE * GRID_SIZE)
                gridBmp.getPixels(pixels, 0, GRID_SIZE, 0, 0, GRID_SIZE, GRID_SIZE)
                for (i in pixels.indices) {
                    val px = pixels[i]
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
                }
            } finally {
                gridBmp.recycle()
            }
            val descriptor = buildDescriptorFromLumaGrid(luma)
            val template = serializeDescriptor(descriptor)

            // Compact 96x96 thumbnail for profile badge & Firestore sync
            val thumbBmp = Bitmap.createScaledBitmap(crop, 96, 96, true)
            val thumbB64 = try {
                val bos = ByteArrayOutputStream()
                thumbBmp.compress(Bitmap.CompressFormat.JPEG, 76, bos)
                Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
            } finally {
                thumbBmp.recycle()
            }

            val normRect = NormalizedFaceRect(
                left = (left.toFloat() / targetW).coerceIn(0f, 1f),
                top = (top.toFloat() / targetH).coerceIn(0f, 1f),
                right = (right.toFloat() / targetW).coerceIn(0f, 1f),
                bottom = (bottom.toFloat() / targetH).coerceIn(0f, 1f)
            )

            return ExtractedFaceResult(
                faceDetected = true,
                template = template,
                thumbnailBase64 = thumbB64,
                confidence = confidence,
                boundingBox = normRect,
                message = "Wajah berhasil dipetakan"
            )
        } finally {
            if (alignedCrop != null && alignedCrop !== rawCrop) {
                alignedCrop.recycle()
            }
            rawCrop.recycle()
        }
    }

    /**
     * Stretches contrast and lifts dark shadows on a bitmap copy so backlit or low-light
     * faces are cleanly recognized by Android's native FaceDetector fallback.
     */
    private fun createContrastBoostedRgb565(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var minL = 255
        var maxL = 0
        for (i in pixels.indices step 2) {
            val px = pixels[i]
            val lum = (Color.red(px) * 30 + Color.green(px) * 59 + Color.blue(px) * 11) / 100
            if (lum < minL) minL = lum
            if (lum > maxL) maxL = lum
        }
        val span = (maxL - minL).coerceAtLeast(24)
        val lut = IntArray(256) { v ->
            val stretched = ((v - minL) * 255f / span).coerceIn(0f, 255f) / 255f
            // Gentle gamma lift (0.72) brightens underexposed shadows without blowing highlights
            (stretched.toDouble().pow(0.72) * 255.0).toInt().coerceIn(0, 255)
        }
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = lut[Color.red(px)]
            val g = lut[Color.green(px)]
            val b = lut[Color.blue(px)]
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val argb = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        return try {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
            Canvas(out).drawBitmap(argb, 0f, 0f, null)
            out
        } finally {
            argb.recycle()
        }
    }

    /**
     * Converts CameraX YUV_420_888 ImageProxy to an upright Bitmap (downscaled safely to <= maxDimension)
     * for live Face ID analysis and real-time PC camera streaming.
     */
    fun imageProxyToUprightBitmap(
        imageProxy: ImageProxy,
        mirrorHorizontal: Boolean = false,
        maxDimension: Int = 540
    ): Bitmap? {
        val planes = imageProxy.planes
        if (planes.size < 3) return null
        val srcW = imageProxy.width
        val srcH = imageProxy.height
        if (srcW <= 0 || srcH <= 0) return null

        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixStride = yPlane.pixelStride
        val uvRowStride = uPlane.rowStride
        val uvPixStride = uPlane.pixelStride

        val step = max(1, max(srcW, srcH) / maxDimension)
        val outW = (srcW / step).coerceAtLeast(16)
        val outH = (srcH / step).coerceAtLeast(16)
        val argb = IntArray(outW * outH)

        for (oy in 0 until outH) {
            val sy = oy * step
            val uvRow = (sy shr 1) * uvRowStride
            val yRow = sy * yRowStride
            for (ox in 0 until outW) {
                val sx = ox * step
                val yIdx = yRow + sx * yPixStride
                val uvIdx = uvRow + (sx shr 1) * uvPixStride

                val yVal = if (yIdx < yBuf.limit()) (yBuf.get(yIdx).toInt() and 0xFF) else 0
                val uVal = if (uvIdx < uBuf.limit()) (uBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0
                val vVal = if (uvIdx < vBuf.limit()) (vBuf.get(uvIdx).toInt() and 0xFF) - 128 else 0

                val r = (yVal + 1.370705f * vVal).toInt().coerceIn(0, 255)
                val g = (yVal - 0.337633f * uVal - 0.698001f * vVal).toInt().coerceIn(0, 255)
                val b = (yVal + 1.732446f * uVal).toInt().coerceIn(0, 255)
                argb[oy * outW + ox] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val rawBmp = Bitmap.createBitmap(argb, outW, outH, Bitmap.Config.ARGB_8888)
        val rotation = imageProxy.imageInfo.rotationDegrees
        if (rotation == 0 && !mirrorHorizontal) return rawBmp

        val matrix = Matrix().apply {
            if (rotation != 0) postRotate(rotation.toFloat())
            if (mirrorHorizontal) postScale(-1f, 1f)
        }
        return try {
            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, false)
        } finally {
            rawBmp.recycle()
        }
    }

    fun bitmapToJpegBytes(bitmap: Bitmap, quality: Int = 58): ByteArray {
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(25, 95), bos)
        return bos.toByteArray()
    }

    private fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun decodeBase64Thumbnail(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val clean = base64.substringAfter("base64,", base64)
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decodes a gallery photo URI into a software-backed Bitmap scaled cleanly to <= maxDimension,
     * applying EXIF orientation automatically on API 28+.
     */
    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDimension: Int = 960): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > maxDimension && longest > 0) {
                        val ratio = maxDimension.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(64),
                            (h * ratio).toInt().coerceAtLeast(64)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sampleSize = 1
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > maxDimension * 2) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
