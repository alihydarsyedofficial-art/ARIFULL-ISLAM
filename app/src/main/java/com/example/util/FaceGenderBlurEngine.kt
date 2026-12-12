package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import android.media.FaceDetector
import com.example.model.FaceBlurMode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class DetectedGender {
    MAN,
    WOMAN,
    UNCERTAIN
}

data class TrackedFaceBlurRegion(
    val trackId: Int,
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float,
    val gender: DetectedGender,
    val confidence: Float
) {
    val areaRatio: Float
        get() = max(0f, rightNorm - leftNorm) * max(0f, bottomNorm - topNorm)

    fun shouldBlur(mode: FaceBlurMode): Boolean = when (mode) {
        FaceBlurMode.ALL_FACES -> true
        FaceBlurMode.WOMEN_FACES -> gender == DetectedGender.WOMAN
        FaceBlurMode.MEN_FACES -> gender == DetectedGender.MAN
        FaceBlurMode.FULL_BLUR, FaceBlurMode.OFF -> false
    }

    fun shouldBlur(isWomenBlurEnabled: Boolean, isMenBlurEnabled: Boolean): Boolean = when {
        isWomenBlurEnabled && isMenBlurEnabled -> true
        isWomenBlurEnabled -> gender == DetectedGender.WOMAN
        isMenBlurEnabled -> gender == DetectedGender.MAN
        else -> false
    }

    fun clampedToMaxArea(
        maxArea: Float = FaceGenderBlurEngine.MAX_SINGLE_FACE_AREA_RATIO
    ): TrackedFaceBlurRegion {
        val w = max(0f, rightNorm - leftNorm)
        val h = max(0f, bottomNorm - topNorm)
        val area = w * h
        if (area <= maxArea || w <= 0f || h <= 0f) return this
        val scale = sqrt(maxArea / area)
        val cx = (leftNorm + rightNorm) * 0.5f
        val cy = (topNorm + bottomNorm) * 0.5f
        val nw = w * scale
        val nh = h * scale
        val l = (cx - nw * 0.5f).coerceIn(0f, 1f)
        val t = (cy - nh * 0.5f).coerceIn(0f, 1f)
        val r = (cx + nw * 0.5f).coerceIn(l, 1f)
        val b = (cy + nh * 0.5f).coerceIn(t, 1f)
        return copy(leftNorm = l, topNorm = t, rightNorm = r, bottomNorm = b)
    }
}

data class FaceScanResult(
    val allTrackedFaces: List<TrackedFaceBlurRegion> = emptyList(),
    val targetMasks: List<TrackedFaceBlurRegion> = emptyList(),
    val menCount: Int = 0,
    val womenCount: Int = 0,
    val isWomenBlurEnabled: Boolean = false,
    val isMenBlurEnabled: Boolean = false
)

data class MlKitClassificationSignals(
    val smilingProbability: Float? = null,
    val leftEyeOpenProbability: Float? = null,
    val rightEyeOpenProbability: Float? = null
) {
    val isBlinkingOrClosed: Boolean
        get() {
            val l = leftEyeOpenProbability
            val r = rightEyeOpenProbability
            return when {
                l != null && r != null -> min(l, r) < 0.25f || (l + r) * 0.5f < 0.35f
                l != null -> l < 0.25f
                r != null -> r < 0.25f
                else -> false
            }
        }

    val isBroadSmile: Boolean
        get() = (smilingProbability ?: 0f) >= 0.70f

    fun smileScoreDelta(): Float {
        val smile = smilingProbability ?: return 0f
        return ((smile - 0.5f) * 0.24f).coerceIn(-0.12f, 0.12f)
    }
}

data class MlKitLandmarkSignals(
    val leftEye: PointF? = null,
    val rightEye: PointF? = null,
    val noseBase: PointF? = null,
    val leftCheek: PointF? = null,
    val rightCheek: PointF? = null,
    val leftEar: PointF? = null,
    val rightEar: PointF? = null,
    val mouthLeft: PointF? = null,
    val mouthRight: PointF? = null,
    val mouthBottom: PointF? = null
)

data class LandmarkMorphometrics(
    val hasStrongLandmarkGeometry: Boolean = false,
    val jawToCheekRatio: Float = 0.78f,
    val chinWidthRatio: Float = 0.46f,
    val browToEyeDistance: Float = 0.30f,
    val browThicknessRatio: Float = 0.11f,
    val eyeApertureRatio: Float = 0.20f,
    val lipFullnessRatio: Float = 0.24f,
    val noseWidthRatio: Float = 0.60f,
    val faceAspectRatio: Float = 0.86f,
    val cheekToJawTaper: Float = 1.20f
)

data class FaceGenderFeatureVector(
    val jawToCheekRatio: Float = 0.78f,
    val chinWidthRatio: Float = 0.46f,
    val browToEyeDistance: Float = 0.30f,
    val browThicknessRatio: Float = 0.11f,
    val eyeApertureRatio: Float = 0.20f,
    val lipFullnessRatio: Float = 0.24f,
    val noseWidthRatio: Float = 0.60f,
    val faceAspectRatio: Float = 0.86f,
    val cheekToJawTaper: Float = 1.20f,
    val chinBeardDarkness: Float = 0.08f,
    val chinStubbleTexture: Float = 0.08f,
    val mustacheDarkness: Float = 0.08f,
    val mustacheTexture: Float = 0.06f,
    val lipChromaticityBoost: Float = 0.25f,
    val eyebrowDarkContrast: Float = 0.20f,
    val eyeLashContrast: Float = 0.16f,
    val sideHairFraming: Float = 0.35f,
    val skinSmoothness: Float = 0.0f,
    val aspectRatio: Float = faceAspectRatio,
    val chinDarkDrop: Float = chinBeardDarkness,
    val mustacheDarkDrop: Float = mustacheDarkness,
    val stubbleTextureDelta: Float = chinStubbleTexture,
    val lipContrast: Float = lipChromaticityBoost,
    val browContrast: Float = eyebrowDarkContrast,
    val sideHairSimilarity: Float = sideHairFraming,
    val mlKitSignals: MlKitClassificationSignals = MlKitClassificationSignals(),
    val landmarkSignals: MlKitLandmarkSignals = MlKitLandmarkSignals()
) {
    val smilingProb: Float?
        get() = mlKitSignals.smilingProbability
}

data class GenderPrediction(
    val gender: DetectedGender,
    val probMan: Float,
    val probWoman: Float
)

object OfflineGenderNeuralModel {
    fun scoreWomanLogit(features: FaceGenderFeatureVector): Float {
        var score = 0f

        val beardOrStubble = max(features.chinDarkDrop, features.chinBeardDarkness) +
            max(features.stubbleTextureDelta, features.chinStubbleTexture) * 0.45f
        val mustacheCue = max(features.mustacheDarkDrop, features.mustacheDarkness) +
            features.mustacheTexture * 0.35f
        if (beardOrStubble > 0.24f || mustacheCue > 0.24f) {
            score -= (beardOrStubble * 1.9f + mustacheCue * 1.5f)
        } else if (beardOrStubble < 0.08f && mustacheCue < 0.08f) {
            score += 0.28f
        }

        val lipCue = max(features.lipContrast, features.lipChromaticityBoost)
        score += (lipCue - 0.22f) * 1.15f
        score += features.mlKitSignals.smileScoreDelta()

        val browCue = max(features.browContrast, features.eyebrowDarkContrast)
        if (browCue > 0.28f) {
            score -= (browCue - 0.24f) * 1.2f
        } else {
            score += 0.10f
        }

        val hairCue = max(features.sideHairSimilarity, features.sideHairFraming)
        if (hairCue > 0.55f) {
            score += 0.55f
        }

        if (features.jawToCheekRatio > 0.82f) {
            score -= (features.jawToCheekRatio - 0.78f) * 4.5f
        } else if (features.jawToCheekRatio < 0.74f) {
            score += (0.78f - features.jawToCheekRatio) * 4.5f
        }

        if (features.cheekToJawTaper > 1.26f) {
            score += (features.cheekToJawTaper - 1.20f) * 2.2f
        } else if (features.cheekToJawTaper < 1.12f) {
            score -= (1.20f - features.cheekToJawTaper) * 2.2f
        }

        val ar = min(features.aspectRatio, features.faceAspectRatio)
        if (ar > 0.90f) {
            score -= (ar - 0.86f) * 2.4f
        } else if (ar < 0.81f) {
            score += (0.86f - ar) * 2.2f
        }

        score += features.skinSmoothness * 0.45f
        return score.coerceIn(-3.0f, 3.0f)
    }

    fun predict(features: FaceGenderFeatureVector): GenderPrediction {
        val logit = scoreWomanLogit(features)
        val probWoman = (1f / (1f + exp(-logit.toDouble()))).toFloat().coerceIn(0.01f, 0.99f)
        val probMan = (1f - probWoman).coerceIn(0.01f, 0.99f)
        val gender = when {
            probWoman >= 0.56f && (probWoman - probMan) >= 0.12f -> DetectedGender.WOMAN
            probMan >= 0.56f && (probMan - probWoman) >= 0.12f -> DetectedGender.MAN
            else -> DetectedGender.UNCERTAIN
        }
        return GenderPrediction(
            gender = gender,
            probMan = probMan,
            probWoman = probWoman
        )
    }

    fun predictGender(features: FaceGenderFeatureVector): DetectedGender = predict(features).gender
}

/**
 * Real on-device face detector + ML Kit classification & appearance-based Men/Women classifier
 * with temporal IoU tracking.
 */
class FaceGenderBlurEngine {

    private val mlKitDetector by lazy {
        FaceDetection.getClient(buildMultiFaceDetectorOptions())
    }

    private val mlKitContourDetector by lazy {
        FaceDetection.getClient(buildContourDetectorOptions())
    }

    private data class ContourMorphRefinement(
        val hasContours: Boolean = false,
        val jawToCheekRatio: Float? = null,
        val cheekToJawTaper: Float? = null,
        val lipFullnessRatio: Float? = null,
        val browToEyeDistance: Float? = null,
        val classification: MlKitClassificationSignals = MlKitClassificationSignals()
    )

    private data class TrackState(
        val id: Int,
        var left: Float,
        var top: Float,
        var right: Float,
        var bottom: Float,
        var womanScoreEma: Float,
        var lastGender: DetectedGender = DetectedGender.UNCERTAIN,
        var missedFrames: Int
    )

    private val tracks = mutableListOf<TrackState>()
    private var nextFallbackTrackId = 10_000

    suspend fun analyzeFrame(frame: Bitmap): List<TrackedFaceBlurRegion> {
        val width = frame.width
        val height = frame.height
        if (width < 32 || height < 32 || frame.isRecycled) return emptyList()

        val detections = detectWithMlKit(frame).ifEmpty { detectWithAndroidFallback(frame) }
        return updateTracksAndBuildRegions(frame, detections)
    }

    suspend fun analyzeFrame(
        frame: Bitmap,
        isWomenBlurEnabled: Boolean,
        isMenBlurEnabled: Boolean
    ): FaceScanResult {
        val tracked = analyzeFrame(frame)
        val menCount = tracked.count { it.gender == DetectedGender.MAN }
        val womenCount = tracked.count { it.gender == DetectedGender.WOMAN }
        val targetMasks = filterTargetMasks(
            regions = tracked,
            isWomenBlurEnabled = isWomenBlurEnabled,
            isMenBlurEnabled = isMenBlurEnabled
        )
        return FaceScanResult(
            allTrackedFaces = tracked,
            targetMasks = targetMasks,
            menCount = menCount,
            womenCount = womenCount,
            isWomenBlurEnabled = isWomenBlurEnabled,
            isMenBlurEnabled = isMenBlurEnabled
        )
    }

    fun reset() {
        tracks.clear()
        nextFallbackTrackId = 10_000
    }

    fun close() {
        tracks.clear()
        runCatching { mlKitDetector.close() }
        runCatching { mlKitContourDetector.close() }
    }

    private data class RawFaceDetection(
        val trackingId: Int?,
        val box: Rect,
        val landmarks: MlKitLandmarkSignals,
        val mlKitSignals: MlKitClassificationSignals,
        val headEulerAngleY: Float = 0f,
        val headEulerAngleZ: Float = 0f,
        val contourRefinement: ContourMorphRefinement = ContourMorphRefinement()
    )

    private suspend fun detectWithMlKit(bitmap: Bitmap): List<RawFaceDetection> {
        return runCatching {
            if (bitmap.isRecycled) return emptyList()
            val input = InputImage.fromBitmap(bitmap, 0)
            val baseFaces = suspendCancellableCoroutine<List<RawFaceDetection>> { cont ->
                mlKitDetector.process(input)
                    .addOnSuccessListener { faces ->
                        if (cont.isActive) {
                            cont.resume(faces.map { face -> faceToRaw(face) })
                        }
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }
            if (baseFaces.isEmpty() || bitmap.isRecycled) return baseFaces
            // Enrich up to 2 largest frontal faces with real ML Kit Facial Contours
            val contourTargetIndices = baseFaces.indices
                .filter { idx ->
                    val b = baseFaces[idx].box
                    b.width() >= 40 && b.height() >= 40 && abs(baseFaces[idx].headEulerAngleY) <= 32f
                }
                .sortedByDescending { idx -> baseFaces[idx].box.width() * baseFaces[idx].box.height() }
                .take(2)
                .toSet()

            baseFaces.mapIndexed { idx, det ->
                if (idx !in contourTargetIndices) {
                    det
                } else {
                    val refinement = runContourRefinement(bitmap, det.box)
                    if (refinement.hasContours) {
                        det.copy(
                            mlKitSignals = fuseClassificationSignals(det.mlKitSignals, refinement.classification),
                            contourRefinement = refinement
                        )
                    } else {
                        det
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun runContourRefinement(
        frame: Bitmap,
        faceBox: Rect
    ): ContourMorphRefinement {
        return runCatching {
            if (frame.isRecycled) return ContourMorphRefinement()
            val padX = (faceBox.width() * 0.22f).toInt()
            val padY = (faceBox.height() * 0.22f).toInt()
            val left = (faceBox.left - padX).coerceIn(0, frame.width - 1)
            val top = (faceBox.top - padY).coerceIn(0, frame.height - 1)
            val right = (faceBox.right + padX).coerceIn(left + 1, frame.width)
            val bottom = (faceBox.bottom + padY).coerceIn(top + 1, frame.height)
            val cropW = right - left
            val cropH = bottom - top
            if (cropW < 36 || cropH < 36) return ContourMorphRefinement()

            val crop = Bitmap.createBitmap(frame, left, top, cropW, cropH)
            try {
                val input = InputImage.fromBitmap(crop, 0)
                val contourFace = suspendCancellableCoroutine<Face?> { cont ->
                    mlKitContourDetector.process(input)
                        .addOnSuccessListener { faces ->
                            if (cont.isActive) {
                                cont.resume(
                                    faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                                )
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } ?: return ContourMorphRefinement()

                val ovalPoints = contourFace.getContour(FaceContour.FACE)?.points.orEmpty()
                var jawToCheek: Float? = null
                var cheekToJaw: Float? = null
                if (ovalPoints.size >= 18) {
                    val minY = ovalPoints.minOf { it.y }
                    val maxY = ovalPoints.maxOf { it.y }
                    val spanY = max(12f, maxY - minY)
                    val cheekBand = ovalPoints.filter { (it.y - minY) / spanY in 0.44f..0.60f }
                    val jawBand = ovalPoints.filter { (it.y - minY) / spanY in 0.74f..0.90f }
                    if (cheekBand.size >= 2 && jawBand.size >= 2) {
                        val cheekW = (cheekBand.maxOf { it.x } - cheekBand.minOf { it.x }).coerceAtLeast(10f)
                        val jawW = (jawBand.maxOf { it.x } - jawBand.minOf { it.x }).coerceAtLeast(6f)
                        jawToCheek = (jawW / cheekW).coerceIn(0.55f, 1.05f)
                        cheekToJaw = (cheekW / jawW).coerceIn(0.95f, 1.70f)
                    }
                }

                val upperLip = contourFace.getContour(FaceContour.UPPER_LIP_TOP)?.points.orEmpty()
                val lowerLip = contourFace.getContour(FaceContour.LOWER_LIP_BOTTOM)?.points.orEmpty()
                val lipFullness = if (upperLip.size >= 3 && lowerLip.size >= 3) {
                    val lipW = (upperLip.maxOf { it.x } - upperLip.minOf { it.x }).coerceAtLeast(8f)
                    val lipH = (lowerLip.maxOf { it.y } - upperLip.minOf { it.y }).coerceAtLeast(2f)
                    (lipH / lipW).coerceIn(0.12f, 0.48f)
                } else {
                    null
                }

                val lBrow = contourFace.getContour(FaceContour.LEFT_EYEBROW_TOP)?.points.orEmpty()
                val rBrow = contourFace.getContour(FaceContour.RIGHT_EYEBROW_TOP)?.points.orEmpty()
                val lEye = contourFace.getContour(FaceContour.LEFT_EYE)?.points.orEmpty()
                val rEye = contourFace.getContour(FaceContour.RIGHT_EYE)?.points.orEmpty()
                val browDist = if (lBrow.isNotEmpty() && lEye.isNotEmpty() && rBrow.isNotEmpty() && rEye.isNotEmpty()) {
                    val browY = ((lBrow.map { it.y }.average() + rBrow.map { it.y }.average()) * 0.5).toFloat()
                    val eyeY = ((lEye.map { it.y }.average() + rEye.map { it.y }.average()) * 0.5).toFloat()
                    val faceH = max(16f, contourFace.boundingBox.height().toFloat())
                    (abs(eyeY - browY) / faceH).coerceIn(0.06f, 0.35f)
                } else {
                    null
                }

                ContourMorphRefinement(
                    hasContours = ovalPoints.isNotEmpty() || lipFullness != null || browDist != null,
                    jawToCheekRatio = jawToCheek,
                    cheekToJawTaper = cheekToJaw,
                    lipFullnessRatio = lipFullness,
                    browToEyeDistance = browDist,
                    classification = MlKitClassificationSignals(
                        smilingProbability = contourFace.smilingProbability,
                        leftEyeOpenProbability = contourFace.leftEyeOpenProbability,
                        rightEyeOpenProbability = contourFace.rightEyeOpenProbability
                    )
                )
            } finally {
                if (!crop.isRecycled) crop.recycle()
            }
        }.getOrDefault(ContourMorphRefinement())
    }

    private fun faceToRaw(face: Face): RawFaceDetection = RawFaceDetection(
        trackingId = face.trackingId,
        box = face.boundingBox,
        landmarks = MlKitLandmarkSignals(
            leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position,
            rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position,
            noseBase = face.getLandmark(FaceLandmark.NOSE_BASE)?.position,
            leftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position,
            rightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position,
            leftEar = face.getLandmark(FaceLandmark.LEFT_EAR)?.position,
            rightEar = face.getLandmark(FaceLandmark.RIGHT_EAR)?.position,
            mouthLeft = face.getLandmark(FaceLandmark.MOUTH_LEFT)?.position,
            mouthRight = face.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position,
            mouthBottom = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        ),
        mlKitSignals = MlKitClassificationSignals(
            smilingProbability = face.smilingProbability,
            leftEyeOpenProbability = face.leftEyeOpenProbability,
            rightEyeOpenProbability = face.rightEyeOpenProbability
        ),
        headEulerAngleY = face.headEulerAngleY,
        headEulerAngleZ = face.headEulerAngleZ
    )

    private fun detectWithAndroidFallback(bitmap: Bitmap): List<RawFaceDetection> {
        return runCatching {
            if (bitmap.isRecycled) return emptyList()
            val evenWidth = bitmap.width and 0xFFFFFFFE.toInt()
            if (evenWidth < 32) return emptyList()
            val rgb565 = Bitmap.createBitmap(evenWidth, bitmap.height, Bitmap.Config.RGB_565)
            try {
                val canvas = Canvas(rgb565)
                canvas.drawBitmap(bitmap, 0f, 0f, null)
                val faces = arrayOfNulls<FaceDetector.Face>(6)
                val count = FaceDetector(evenWidth, bitmap.height, 6).findFaces(rgb565, faces)
                val result = mutableListOf<RawFaceDetection>()
                val mid = PointF()
                for (i in 0 until count) {
                    val f = faces[i] ?: continue
                    if (f.confidence() < 0.35f) continue
                    f.getMidPoint(mid)
                    val eyeDist = f.eyesDistance().coerceAtLeast(8f)
                    val halfW = eyeDist * 1.2f
                    val top = (mid.y - eyeDist * 1.15f).toInt()
                    val bottom = (mid.y + eyeDist * 1.65f).toInt()
                    val left = (mid.x - halfW).toInt()
                    val right = (mid.x + halfW).toInt()
                    result.add(
                        RawFaceDetection(
                            trackingId = null,
                            box = Rect(left, top, right, bottom),
                            landmarks = MlKitLandmarkSignals(
                                leftEye = PointF(mid.x - eyeDist * 0.5f, mid.y),
                                rightEye = PointF(mid.x + eyeDist * 0.5f, mid.y),
                                noseBase = PointF(mid.x, mid.y + eyeDist * 0.5f),
                                mouthLeft = PointF(mid.x - eyeDist * 0.4f, mid.y + eyeDist * 0.95f),
                                mouthRight = PointF(mid.x + eyeDist * 0.4f, mid.y + eyeDist * 0.95f),
                                mouthBottom = PointF(mid.x, mid.y + eyeDist * 1.1f)
                            ),
                            mlKitSignals = MlKitClassificationSignals()
                        )
                    )
                }
                result
            } finally {
                if (!rgb565.isRecycled) rgb565.recycle()
            }
        }.getOrDefault(emptyList())
    }

    private fun updateTracksAndBuildRegions(
        frame: Bitmap,
        detections: List<RawFaceDetection>
    ): List<TrackedFaceBlurRegion> {
        val w = frame.width.toFloat()
        val h = frame.height.toFloat()
        val matchedTrackIds = HashSet<Int>()

        for (det in detections) {
            val bw = det.box.width().coerceAtLeast(8)
            val bh = det.box.height().coerceAtLeast(8)
            val padX = (bw * 0.12f)
            val padTop = (bh * 0.14f)
            val padBottom = (bh * 0.08f)

            val normL = ((det.box.left - padX) / w).coerceIn(0f, 1f)
            val normT = ((det.box.top - padTop) / h).coerceIn(0f, 1f)
            val normR = ((det.box.right + padX) / w).coerceIn(0f, 1f)
            val normB = ((det.box.bottom + padBottom) / h).coerceIn(0f, 1f)
            val boxW = normR - normL
            val boxH = normB - normT
            if (boxW < 0.035f || boxH < 0.04f) continue
            if (boxW > 0.85f && boxH > 0.88f) continue

            val frameWomanScore = estimateWomanScore(frame, det)
            val reliability = computeClassificationReliability(
                classification = det.mlKitSignals,
                headEulerAngleY = det.headEulerAngleY,
                headEulerAngleZ = det.headEulerAngleZ,
                hasContours = det.contourRefinement.hasContours
            )

            val existing = findMatchingTrack(det.trackingId, normL, normT, normR, normB)
            if (existing != null) {
                val alphaBox = 0.55f
                val alphaGender = (0.34f * reliability).coerceIn(0.06f, 0.38f)
                existing.left = existing.left * (1f - alphaBox) + normL * alphaBox
                existing.top = existing.top * (1f - alphaBox) + normT * alphaBox
                existing.right = existing.right * (1f - alphaBox) + normR * alphaBox
                existing.bottom = existing.bottom * (1f - alphaBox) + normB * alphaBox
                existing.womanScoreEma =
                    existing.womanScoreEma * (1f - alphaGender) + frameWomanScore * alphaGender
                existing.missedFrames = 0
                matchedTrackIds.add(existing.id)
            } else {
                val id = det.trackingId ?: nextFallbackTrackId++
                tracks.add(
                    TrackState(
                        id = id,
                        left = normL,
                        top = normT,
                        right = normR,
                        bottom = normB,
                        womanScoreEma = frameWomanScore * reliability.coerceAtLeast(0.55f),
                        missedFrames = 0
                    )
                )
                matchedTrackIds.add(id)
            }
        }

        val iter = tracks.iterator()
        while (iter.hasNext()) {
            val t = iter.next()
            if (t.id !in matchedTrackIds) {
                t.missedFrames++
                if (t.missedFrames > 2) {
                    iter.remove()
                }
            }
        }

        return tracks.map { t ->
            val womanProb = (1f / (1f + exp(-t.womanScoreEma.toDouble()))).toFloat().coerceIn(0.01f, 0.99f)
            val gender = resolveHysteresisGender(womanProb, t.lastGender)
            t.lastGender = gender
            val confidence = max(womanProb, 1f - womanProb).coerceIn(0.5f, 0.99f)
            TrackedFaceBlurRegion(
                trackId = t.id,
                leftNorm = t.left,
                topNorm = t.top,
                rightNorm = t.right,
                bottomNorm = t.bottom,
                gender = gender,
                confidence = confidence
            )
        }
    }

    private fun findMatchingTrack(
        trackingId: Int?,
        l: Float,
        t: Float,
        r: Float,
        b: Float
    ): TrackState? {
        if (trackingId != null) {
            tracks.firstOrNull { it.id == trackingId }?.let { return it }
        }
        var best: TrackState? = null
        var bestIou = 0.28f
        for (track in tracks) {
            val iou = computeIou(track.left, track.top, track.right, track.bottom, l, t, r, b)
            if (iou > bestIou) {
                bestIou = iou
                best = track
            }
        }
        return best
    }

    private fun estimateWomanScore(bmp: Bitmap, det: RawFaceDetection): Float {
        val bw = det.box.width().coerceAtLeast(16)
        val bh = det.box.height().coerceAtLeast(16)
        val x0 = det.box.left
        val y0 = det.box.top
        val lm = det.landmarks

        val forehead = sampleRegionStats(
            bmp,
            x0 + (bw * 0.28f).toInt(),
            y0 + (bh * 0.14f).toInt(),
            x0 + (bw * 0.72f).toInt(),
            y0 + (bh * 0.30f).toInt()
        )
        val cheeks = sampleRegionStats(
            bmp,
            x0 + (bw * 0.22f).toInt(),
            y0 + (bh * 0.44f).toInt(),
            x0 + (bw * 0.78f).toInt(),
            y0 + (bh * 0.62f).toInt()
        )
        val skinLuma = (forehead.meanLuma * 0.5f + cheeks.meanLuma * 0.5f).coerceAtLeast(20f)
        val skinRedIndex = cheeks.meanRedIndex

        val chinYStart = lm.mouthBottom?.y?.toInt() ?: (y0 + (bh * 0.74f).toInt())
        val chin = sampleRegionStats(
            bmp,
            x0 + (bw * 0.24f).toInt(),
            chinYStart,
            x0 + (bw * 0.76f).toInt(),
            y0 + (bh * 0.98f).toInt()
        )
        val mustacheYStart = lm.noseBase?.y?.toInt() ?: (y0 + (bh * 0.60f).toInt())
        val mustacheYEnd = lm.mouthLeft?.y?.toInt()?.coerceAtLeast(mustacheYStart + 3)
            ?: (y0 + (bh * 0.72f).toInt())
        val mustache = sampleRegionStats(
            bmp,
            x0 + (bw * 0.32f).toInt(),
            mustacheYStart,
            x0 + (bw * 0.68f).toInt(),
            mustacheYEnd
        )

        val chinDarkDrop = ((skinLuma - chin.meanLuma) / skinLuma).coerceIn(-0.4f, 0.7f)
        val mustacheDarkDrop = ((skinLuma - mustache.meanLuma) / skinLuma).coerceIn(-0.4f, 0.7f)
        val stubbleTextureDelta = ((chin.meanGrad - cheeks.meanGrad) / 35f).coerceIn(-0.5f, 1.0f)

        val mouthL = lm.mouthLeft?.x?.toInt() ?: (x0 + (bw * 0.35f).toInt())
        val mouthR = lm.mouthRight?.x?.toInt() ?: (x0 + (bw * 0.65f).toInt())
        val mouthCenterY =
            ((lm.mouthLeft?.y ?: (y0 + bh * 0.73f)) + (lm.mouthRight?.y ?: (y0 + bh * 0.73f))) * 0.5f
        val lips = sampleRegionStats(
            bmp,
            min(mouthL, mouthR),
            (mouthCenterY - bh * 0.04f).toInt(),
            max(mouthL, mouthR).coerceAtLeast(min(mouthL, mouthR) + 4),
            (mouthCenterY + bh * 0.06f).toInt()
        )
        val lipContrast = ((lips.meanRedIndex - skinRedIndex) / 18f).coerceIn(-0.6f, 1.4f)

        val eyeY =
            ((lm.leftEye?.y ?: (y0 + bh * 0.38f)) + (lm.rightEye?.y ?: (y0 + bh * 0.38f))) * 0.5f
        val brow = sampleRegionStats(
            bmp,
            x0 + (bw * 0.22f).toInt(),
            (eyeY - bh * 0.14f).toInt(),
            x0 + (bw * 0.78f).toInt(),
            (eyeY - bh * 0.04f).toInt()
        )
        val browContrast =
            ((forehead.meanLuma - brow.meanLuma) / max(20f, forehead.meanLuma)).coerceIn(-0.3f, 0.7f)

        val leftMargin = sampleRegionStats(
            bmp,
            x0 - (bw * 0.22f).toInt(),
            y0 + (bh * 0.50f).toInt(),
            x0 + (bw * 0.05f).toInt(),
            y0 + (bh * 1.08f).toInt()
        )
        val rightMargin = sampleRegionStats(
            bmp,
            x0 + (bw * 0.95f).toInt(),
            y0 + (bh * 0.50f).toInt(),
            x0 + (bw * 1.22f).toInt(),
            y0 + (bh * 1.08f).toInt()
        )
        val topHair = sampleRegionStats(
            bmp,
            x0 + (bw * 0.22f).toInt(),
            y0 - (bh * 0.14f).toInt(),
            x0 + (bw * 0.78f).toInt(),
            y0 + (bh * 0.06f).toInt()
        )
        val sideSimilarToTopHair =
            (abs(leftMargin.meanLuma - topHair.meanLuma) < 28f && leftMargin.meanLuma < skinLuma * 0.85f) &&
                (abs(rightMargin.meanLuma - topHair.meanLuma) < 28f && rightMargin.meanLuma < skinLuma * 0.85f)

        val morph = extractLandmarkMorphometrics(
            landmarks = lm,
            classification = det.mlKitSignals,
            boxWidth = bw.toFloat(),
            boxHeight = bh.toFloat(),
            headEulerAngleY = det.headEulerAngleY
        )
        val contour = det.contourRefinement
        val refinedJawToCheek = contour.jawToCheekRatio?.let { it * 0.65f + morph.jawToCheekRatio * 0.35f }
            ?: morph.jawToCheekRatio
        val refinedCheekToJaw = contour.cheekToJawTaper?.let { it * 0.65f + morph.cheekToJawTaper * 0.35f }
            ?: morph.cheekToJawTaper
        val refinedLipFullness = contour.lipFullnessRatio?.let { it * 0.65f + morph.lipFullnessRatio * 0.35f }
            ?: morph.lipFullnessRatio
        val refinedBrowDist = contour.browToEyeDistance?.let { it * 0.65f + morph.browToEyeDistance * 0.35f }
            ?: morph.browToEyeDistance

        val features = FaceGenderFeatureVector(
            jawToCheekRatio = refinedJawToCheek,
            chinWidthRatio = morph.chinWidthRatio,
            browToEyeDistance = refinedBrowDist,
            browThicknessRatio = morph.browThicknessRatio,
            eyeApertureRatio = morph.eyeApertureRatio,
            lipFullnessRatio = refinedLipFullness,
            noseWidthRatio = morph.noseWidthRatio,
            faceAspectRatio = morph.faceAspectRatio,
            cheekToJawTaper = refinedCheekToJaw,
            chinBeardDarkness = chinDarkDrop,
            chinStubbleTexture = stubbleTextureDelta,
            mustacheDarkness = mustacheDarkDrop,
            mustacheTexture = stubbleTextureDelta * 0.75f,
            lipChromaticityBoost = lipContrast,
            eyebrowDarkContrast = browContrast,
            eyeLashContrast = browContrast * 0.7f,
            sideHairFraming = if (sideSimilarToTopHair) 0.85f else 0.15f,
            skinSmoothness = ((0.12f - stubbleTextureDelta) * 0.6f).coerceIn(-0.5f, 0.5f),
            mlKitSignals = det.mlKitSignals,
            landmarkSignals = lm
        )
        return OfflineGenderNeuralModel.scoreWomanLogit(features)
    }

    private data class RegionStats(
        val meanLuma: Float,
        val meanRedIndex: Float,
        val meanGrad: Float
    )

    private fun sampleRegionStats(
        bmp: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): RegionStats {
        val x1 = left.coerceIn(0, bmp.width - 1)
        val y1 = top.coerceIn(0, bmp.height - 1)
        val x2 = right.coerceIn(x1 + 1, bmp.width)
        val y2 = bottom.coerceIn(y1 + 1, bmp.height)

        val stepX = max(1, (x2 - x1) / 10)
        val stepY = max(1, (y2 - y1) / 8)
        var sumLuma = 0f
        var sumRedIdx = 0f
        var sumGrad = 0f
        var count = 0
        var prevLuma = -1f

        var y = y1
        while (y < y2) {
            var x = x1
            prevLuma = -1f
            while (x < x2) {
                val px = bmp.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val redIdx = r - 0.5f * (g + b)
                sumLuma += luma
                sumRedIdx += redIdx
                if (prevLuma >= 0f) {
                    sumGrad += abs(luma - prevLuma)
                }
                prevLuma = luma
                count++
                x += stepX
            }
            y += stepY
        }
        if (count == 0) return RegionStats(128f, 0f, 0f)
        return RegionStats(
            meanLuma = sumLuma / count,
            meanRedIndex = sumRedIdx / count,
            meanGrad = sumGrad / count
        )
    }

    companion object {
        const val MAX_SINGLE_FACE_AREA_RATIO: Float = 0.42f

        fun buildMultiFaceDetectorOptions(): FaceDetectorOptions =
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setMinFaceSize(0.06f)
                .enableTracking()
                .build()

        fun buildContourDetectorOptions(): FaceDetectorOptions =
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setMinFaceSize(0.18f)
                .build()

        fun filterTargetMasks(
            regions: List<TrackedFaceBlurRegion>,
            mode: FaceBlurMode
        ): List<TrackedFaceBlurRegion> {
            if (mode == FaceBlurMode.OFF || mode == FaceBlurMode.FULL_BLUR) return emptyList()
            return filterTargetMasks(
                regions = regions,
                isWomenBlurEnabled = mode.isWomenBlurEnabled,
                isMenBlurEnabled = mode.isMenBlurEnabled
            )
        }

        fun filterTargetMasks(
            regions: List<TrackedFaceBlurRegion>,
            isWomenBlurEnabled: Boolean,
            isMenBlurEnabled: Boolean
        ): List<TrackedFaceBlurRegion> {
            if (!isWomenBlurEnabled && !isMenBlurEnabled) return emptyList()
            return suppressOverlappingRegions(regions)
                .filter {
                    it.shouldBlur(
                        isWomenBlurEnabled = isWomenBlurEnabled,
                        isMenBlurEnabled = isMenBlurEnabled
                    )
                }
                .map { it.clampedToMaxArea(MAX_SINGLE_FACE_AREA_RATIO) }
        }

        fun fuseClassificationSignals(
            primary: MlKitClassificationSignals,
            contourRefined: MlKitClassificationSignals
        ): MlKitClassificationSignals {
            fun blend(a: Float?, b: Float?): Float? = when {
                a != null && b != null -> (a * 0.40f + b * 0.60f).coerceIn(0f, 1f)
                b != null -> b.coerceIn(0f, 1f)
                a != null -> a.coerceIn(0f, 1f)
                else -> null
            }
            return MlKitClassificationSignals(
                smilingProbability = blend(
                    primary.smilingProbability,
                    contourRefined.smilingProbability
                ),
                leftEyeOpenProbability = blend(
                    primary.leftEyeOpenProbability,
                    contourRefined.leftEyeOpenProbability
                ),
                rightEyeOpenProbability = blend(
                    primary.rightEyeOpenProbability,
                    contourRefined.rightEyeOpenProbability
                )
            )
        }

        fun computeClassificationReliability(
            classification: MlKitClassificationSignals,
            headEulerAngleY: Float,
            headEulerAngleZ: Float,
            hasContours: Boolean
        ): Float {
            var reliability = 1.0f
            val absYaw = abs(headEulerAngleY)
            val absRoll = abs(headEulerAngleZ)
            if (absYaw > 20f) {
                reliability *= (1f - ((absYaw - 20f) / 45f) * 0.55f).coerceIn(0.25f, 1f)
            }
            if (absRoll > 18f) {
                reliability *= (1f - ((absRoll - 18f) / 40f) * 0.25f).coerceIn(0.5f, 1f)
            }
            if (classification.isBlinkingOrClosed) {
                reliability *= 0.45f
            }
            if (!hasContours) {
                reliability *= 0.90f
            }
            return reliability.coerceIn(0.05f, 1.0f)
        }

        fun resolveHysteresisGender(
            womanProb: Float,
            previousGender: DetectedGender
        ): DetectedGender {
            val p = womanProb.coerceIn(0f, 1f)
            return when (previousGender) {
                DetectedGender.WOMAN -> when {
                    p >= 0.50f -> DetectedGender.WOMAN
                    p <= 0.42f -> DetectedGender.MAN
                    else -> DetectedGender.UNCERTAIN
                }
                DetectedGender.MAN -> when {
                    p <= 0.50f -> DetectedGender.MAN
                    p >= 0.58f -> DetectedGender.WOMAN
                    else -> DetectedGender.UNCERTAIN
                }
                DetectedGender.UNCERTAIN -> when {
                    p >= 0.58f -> DetectedGender.WOMAN
                    p <= 0.42f -> DetectedGender.MAN
                    else -> DetectedGender.UNCERTAIN
                }
            }
        }

        fun computeAspectPreservingSampleSize(
            viewWidth: Int,
            viewHeight: Int,
            maxSide: Int = 384
        ): Pair<Int, Int> {
            val safeW = max(1, viewWidth)
            val safeH = max(1, viewHeight)
            val scale = min(1f, maxSide.toFloat() / max(safeW, safeH).toFloat())
            val rawW = max(32, (safeW * scale).toInt())
            val rawH = max(32, (safeH * scale).toInt())
            val evenW = (rawW and 0xFFFFFFFE.toInt()).coerceAtLeast(32)
            val evenH = (rawH and 0xFFFFFFFE.toInt()).coerceAtLeast(32)
            return evenW to evenH
        }

        fun suppressOverlappingRegions(
            regions: List<TrackedFaceBlurRegion>,
            iouThreshold: Float = 0.45f
        ): List<TrackedFaceBlurRegion> {
            if (regions.size <= 1) return regions
            val droppedIds = HashSet<Int>()
            for (i in regions.indices) {
                val a = regions[i]
                if (a.trackId in droppedIds) continue
                for (j in regions.indices) {
                    if (i == j) continue
                    val b = regions[j]
                    if (b.trackId in droppedIds) continue
                    val iou = computeIou(
                        a.leftNorm, a.topNorm, a.rightNorm, a.bottomNorm,
                        b.leftNorm, b.topNorm, b.rightNorm, b.bottomNorm
                    )
                    if (iou >= iouThreshold) {
                        if (a.confidence >= b.confidence) {
                            droppedIds.add(b.trackId)
                        } else {
                            droppedIds.add(a.trackId)
                            break
                        }
                    }
                }
            }
            return regions.filter { it.trackId !in droppedIds }
        }

        fun extractLandmarkMorphometrics(
            landmarks: MlKitLandmarkSignals,
            classification: MlKitClassificationSignals,
            boxWidth: Float,
            boxHeight: Float,
            headEulerAngleY: Float
        ): LandmarkMorphometrics {
            val bw = max(16f, boxWidth)
            val bh = max(16f, boxHeight)
            val faceAspectRatio = (bw / bh).coerceIn(0.55f, 1.35f)

            val mouthW = if (landmarks.mouthLeft != null && landmarks.mouthRight != null) {
                hypot(
                    landmarks.mouthRight.x - landmarks.mouthLeft.x,
                    landmarks.mouthRight.y - landmarks.mouthLeft.y
                )
            } else {
                bw * 0.42f
            }

            val cheekOrEarW = if (landmarks.leftCheek != null && landmarks.rightCheek != null) {
                hypot(
                    landmarks.rightCheek.x - landmarks.leftCheek.x,
                    landmarks.rightCheek.y - landmarks.leftCheek.y
                )
            } else if (landmarks.leftEar != null && landmarks.rightEar != null) {
                hypot(
                    landmarks.rightEar.x - landmarks.leftEar.x,
                    landmarks.rightEar.y - landmarks.leftEar.y
                ) * 0.78f
            } else {
                bw * 0.76f
            }.coerceAtLeast(12f)

            val jawToCheekRatio = (mouthW / cheekOrEarW).coerceIn(0.55f, 1.15f)
            val chinWidthRatio = (mouthW / bw).coerceIn(0.28f, 0.75f)
            val cheekToJawTaper = (cheekOrEarW / max(8f, mouthW)).coerceIn(0.85f, 1.65f)

            val eyeCenterY = if (landmarks.leftEye != null && landmarks.rightEye != null) {
                (landmarks.leftEye.y + landmarks.rightEye.y) * 0.5f
            } else {
                null
            }
            val noseY = landmarks.noseBase?.y
            val midfaceDist = if (eyeCenterY != null && noseY != null) {
                abs(noseY - eyeCenterY)
            } else {
                bh * 0.25f
            }
            val browToEyeDistance = (midfaceDist / bh).coerceIn(0.15f, 0.45f)
            val noseWidthRatio = (mouthW * 0.85f / bw).coerceIn(0.35f, 0.85f)
            val browThicknessRatio =
                (0.14f - (jawToCheekRatio - 0.75f) * 0.12f).coerceIn(0.05f, 0.22f)
            val eyeApertureRatio = (
                (
                    (classification.leftEyeOpenProbability ?: 0.8f) +
                        (classification.rightEyeOpenProbability ?: 0.8f)
                    ) * 0.14f
                ).coerceIn(0.10f, 0.35f)
            val mouthBottomY = landmarks.mouthBottom?.y
            val mouthTopY = if (landmarks.mouthLeft != null && landmarks.mouthRight != null) {
                (landmarks.mouthLeft.y + landmarks.mouthRight.y) * 0.5f
            } else {
                null
            }
            val lipHeight = if (mouthBottomY != null && mouthTopY != null) {
                abs(mouthBottomY - mouthTopY)
            } else {
                mouthW * 0.22f
            }
            val lipFullnessRatio = (lipHeight / max(8f, mouthW)).coerceIn(0.12f, 0.45f)

            val hasStrong = abs(headEulerAngleY) <= 28f &&
                (landmarks.leftEye != null || landmarks.rightEye != null) &&
                (landmarks.mouthLeft != null || landmarks.mouthRight != null)

            return LandmarkMorphometrics(
                hasStrongLandmarkGeometry = hasStrong,
                jawToCheekRatio = jawToCheekRatio,
                chinWidthRatio = chinWidthRatio,
                browToEyeDistance = browToEyeDistance,
                browThicknessRatio = browThicknessRatio,
                eyeApertureRatio = eyeApertureRatio,
                lipFullnessRatio = lipFullnessRatio,
                noseWidthRatio = noseWidthRatio,
                faceAspectRatio = faceAspectRatio,
                cheekToJawTaper = cheekToJawTaper
            )
        }

        private fun computeIou(
            l1: Float, t1: Float, r1: Float, b1: Float,
            l2: Float, t2: Float, r2: Float, b2: Float
        ): Float {
            val ix1 = max(l1, l2)
            val iy1 = max(t1, t2)
            val ix2 = min(r1, r2)
            val iy2 = min(b1, b2)
            val inter = max(0f, ix2 - ix1) * max(0f, iy2 - iy1)
            if (inter <= 0f) return 0f
            val a1 = max(0f, r1 - l1) * max(0f, b1 - t1)
            val a2 = max(0f, r2 - l2) * max(0f, b2 - t2)
            return inter / max(1e-5f, a1 + a2 - inter)
        }
    }
}
