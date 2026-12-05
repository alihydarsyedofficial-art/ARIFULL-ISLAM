package com.example

import android.content.Context
import android.graphics.PointF
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaApiClient
import com.example.data.StreamCandidate
import com.example.model.FaceBlurMode
import com.example.model.MediaItem
import com.example.model.SafetySettings
import com.example.service.AudioStreamPreloader
import com.example.service.PrebufferedHttpMediaDataSource
import com.example.util.DetectedGender
import com.example.util.DownloadFormatResolver
import com.example.util.FaceGenderBlurEngine
import com.example.util.FaceGenderFeatureVector
import com.example.util.MediaContainer
import com.example.util.MlKitClassificationSignals
import com.example.util.MlKitLandmarkSignals
import com.example.util.OfflineGenderNeuralModel
import com.example.util.TrackedFaceBlurRegion
import com.example.util.UrlSecurity
import com.example.util.ZoneCatalog
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Trick A4if Tube", appName)
    }

    @Test
    fun `strict https validator blocks local and private hosts`() {
        assertTrue(UrlSecurity.validateStrictHttpsUrl("https://api.openai.com/v1/chat/completions").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("http://api.openai.com/v1/chat/completions").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://localhost:8080/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://127.0.0.1/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://192.168.1.5/api").valid)
        assertFalse(UrlSecurity.validateStrictHttpsUrl("https://169.254.169.254/latest/meta-data").valid)
    }

    @Test
    fun `zone filter enforces safety and topic lock`() {
        val cidItem = MediaItem(
            id = "abc12345678",
            title = "CID Full Episode Sony TV",
            channel = "SET India",
            thumbnailUrl = ""
        )
        val adultItem = MediaItem(
            id = "def12345678",
            title = "18+ Hot Uncensored Clip",
            channel = "Test",
            thumbnailUrl = ""
        )
        val safety = SafetySettings(safe18Plus = true)
        assertTrue(ZoneCatalog.matchesZoneCategory(cidItem, "cid", "", safety))
        assertFalse(ZoneCatalog.matchesZoneCategory(adultItem, "explore", "", safety))
        assertFalse(ZoneCatalog.matchesZoneCategory(cidItem, "cid", "Arijit", safety))
    }

    @Test
    fun `duration text parser handles mm_ss and hh_mm_ss`() {
        assertEquals(295L, MediaApiClient.parseDurationTextToSec("4:55"))
        assertEquals(900L, MediaApiClient.parseDurationTextToSec("15:00"))
        assertEquals(3905L, MediaApiClient.parseDurationTextToSec("1:05:05"))
    }

    @Test
    fun `face blur mode filters woman man uncertain and full blur accurately`() {
        val woman = TrackedFaceBlurRegion(1, 0.1f, 0.1f, 0.3f, 0.3f, DetectedGender.WOMAN, 0.85f)
        val man = TrackedFaceBlurRegion(2, 0.4f, 0.1f, 0.6f, 0.3f, DetectedGender.MAN, 0.85f)
        val uncertain = TrackedFaceBlurRegion(3, 0.7f, 0.1f, 0.9f, 0.3f, DetectedGender.UNCERTAIN, 0.1f)

        // Women Blur must blur ONLY confirmed WOMAN faces (never MAN, never UNCERTAIN)
        assertTrue(woman.shouldBlur(FaceBlurMode.WOMEN_FACES))
        assertFalse(man.shouldBlur(FaceBlurMode.WOMEN_FACES))
        assertFalse(uncertain.shouldBlur(FaceBlurMode.WOMEN_FACES))

        // Men Blur must blur ONLY confirmed MAN faces (never WOMAN, never UNCERTAIN)
        assertTrue(man.shouldBlur(FaceBlurMode.MEN_FACES))
        assertFalse(woman.shouldBlur(FaceBlurMode.MEN_FACES))
        assertFalse(uncertain.shouldBlur(FaceBlurMode.MEN_FACES))

        // All Faces Blur covers every detected face
        assertTrue(woman.shouldBlur(FaceBlurMode.ALL_FACES))
        assertTrue(man.shouldBlur(FaceBlurMode.ALL_FACES))
        assertTrue(uncertain.shouldBlur(FaceBlurMode.ALL_FACES))

        // Full Blur and Off do not draw per-face ovals
        assertFalse(man.shouldBlur(FaceBlurMode.FULL_BLUR))
        assertFalse(woman.shouldBlur(FaceBlurMode.FULL_BLUR))
        assertFalse(man.shouldBlur(FaceBlurMode.OFF))

        assertEquals(FaceBlurMode.ALL_FACES, FaceBlurMode.fromGenderToggles(blurWomen = true, blurMen = true))
        assertEquals(FaceBlurMode.WOMEN_FACES, FaceBlurMode.fromGenderToggles(blurWomen = true, blurMen = false))
        assertEquals(FaceBlurMode.MEN_FACES, FaceBlurMode.fromGenderToggles(blurWomen = false, blurMen = true))
        assertEquals(FaceBlurMode.OFF, FaceBlurMode.fromGenderToggles(blurWomen = false, blurMen = false))

        // Verify explicit isWomenBlurEnabled / isMenBlurEnabled / isFullFrameBlurEnabled invariants
        assertTrue(FaceBlurMode.WOMEN_FACES.isWomenBlurEnabled)
        assertFalse(FaceBlurMode.WOMEN_FACES.isMenBlurEnabled)
        assertFalse(FaceBlurMode.WOMEN_FACES.isFullFrameBlurEnabled)

        assertFalse(FaceBlurMode.MEN_FACES.isWomenBlurEnabled)
        assertTrue(FaceBlurMode.MEN_FACES.isMenBlurEnabled)
        assertFalse(FaceBlurMode.MEN_FACES.isFullFrameBlurEnabled)

        assertTrue(FaceBlurMode.ALL_FACES.isWomenBlurEnabled)
        assertTrue(FaceBlurMode.ALL_FACES.isMenBlurEnabled)
        assertFalse(FaceBlurMode.ALL_FACES.isFullFrameBlurEnabled)

        assertFalse(FaceBlurMode.FULL_BLUR.isWomenBlurEnabled)
        assertFalse(FaceBlurMode.FULL_BLUR.isMenBlurEnabled)
        assertTrue(FaceBlurMode.FULL_BLUR.isFullFrameBlurEnabled)
    }

    @Test
    fun `face gender blur engine configures ML Kit CLASSIFICATION_MODE_ALL and prevents full-frame or cross-gender blur`() {
        val expectedPrimary = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
            .setMinFaceSize(0.06f)
            .enableTracking()
            .build()
        val expectedContour = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setMinFaceSize(0.18f)
            .build()
        assertEquals(expectedPrimary, FaceGenderBlurEngine.buildMultiFaceDetectorOptions())
        assertEquals(expectedContour, FaceGenderBlurEngine.buildContourDetectorOptions())

        val blinkSignals = MlKitClassificationSignals(smilingProbability = 0.1f, leftEyeOpenProbability = 0.12f, rightEyeOpenProbability = 0.18f)
        assertTrue(blinkSignals.isBlinkingOrClosed)
        assertFalse(blinkSignals.isBroadSmile)

        val smileSignals = MlKitClassificationSignals(smilingProbability = 0.88f, leftEyeOpenProbability = 0.92f, rightEyeOpenProbability = 0.90f)
        assertTrue(smileSignals.isBroadSmile)
        assertFalse(smileSignals.isBlinkingOrClosed)

        val woman = TrackedFaceBlurRegion(1, 0.10f, 0.10f, 0.30f, 0.35f, DetectedGender.WOMAN, 0.88f)
        val man = TrackedFaceBlurRegion(2, 0.45f, 0.10f, 0.65f, 0.35f, DetectedGender.MAN, 0.89f)
        val uncertain = TrackedFaceBlurRegion(3, 0.70f, 0.10f, 0.85f, 0.35f, DetectedGender.UNCERTAIN, 0.52f)
        val oversizedWoman = TrackedFaceBlurRegion(4, 0.0f, 0.0f, 1.0f, 1.0f, DetectedGender.WOMAN, 0.91f)
        val regions = listOf(woman, man, uncertain, oversizedWoman)

        // Women toggle ONLY masks confirmed WOMAN faces and clamps any oversized box so it never becomes full-frame blur
        val womenOnly = FaceGenderBlurEngine.filterTargetMasks(regions, isWomenBlurEnabled = true, isMenBlurEnabled = false)
        assertEquals(listOf(1, 4), womenOnly.map { it.trackId })
        assertTrue(womenOnly.all { it.gender == DetectedGender.WOMAN })
        val clamped = womenOnly.first { it.trackId == 4 }
        assertTrue("Oversized face box must be clamped below full-frame coverage", clamped.areaRatio <= FaceGenderBlurEngine.MAX_SINGLE_FACE_AREA_RATIO + 0.01f)

        // Men toggle ONLY masks confirmed MAN faces — zero cross-contamination with WOMAN or UNCERTAIN
        val menOnly = FaceGenderBlurEngine.filterTargetMasks(regions, isWomenBlurEnabled = false, isMenBlurEnabled = true)
        assertEquals(listOf(2), menOnly.map { it.trackId })
        assertTrue(menOnly.all { it.gender == DetectedGender.MAN })

        // FULL_BLUR and OFF never emit per-face masks
        assertTrue(FaceGenderBlurEngine.filterTargetMasks(regions, FaceBlurMode.FULL_BLUR).isEmpty())
        assertTrue(FaceGenderBlurEngine.filterTargetMasks(regions, FaceBlurMode.OFF).isEmpty())

        // Verify Stage-1 + Stage-2 ML Kit classification fusion prefers higher-res cropped ROI values
        val fused = FaceGenderBlurEngine.fuseClassificationSignals(
            primary = MlKitClassificationSignals(0.20f, 0.80f, 0.70f),
            contourRefined = MlKitClassificationSignals(0.80f, 0.20f, 0.30f)
        )
        assertEquals(0.56f, fused.smilingProbability!!, 0.01f)
        assertEquals(0.44f, fused.leftEyeOpenProbability!!, 0.01f)
        assertEquals(0.46f, fused.rightEyeOpenProbability!!, 0.01f)

        // Verify reliability gating attenuates blinking & steep profile yaw relative to clear frontal frames
        val clearFrontal = FaceGenderBlurEngine.computeClassificationReliability(
            classification = MlKitClassificationSignals(0.10f, 0.94f, 0.92f),
            headEulerAngleY = 4f,
            headEulerAngleZ = 2f,
            hasContours = true
        )
        val blinkingProfile = FaceGenderBlurEngine.computeClassificationReliability(
            classification = blinkSignals,
            headEulerAngleY = 42f,
            headEulerAngleZ = 28f,
            hasContours = false
        )
        assertTrue("Clear frontal ML Kit frame should have high reliability ($clearFrontal)", clearFrontal >= 0.95f)
        assertTrue("Blinking steep-profile frame must be strongly attenuated ($blinkingProfile)", blinkingProfile < 0.50f)

        // Verify hysteresis prevents cross-contamination flips near the 0.50 decision boundary
        assertEquals(DetectedGender.WOMAN, FaceGenderBlurEngine.resolveHysteresisGender(0.53f, DetectedGender.WOMAN))
        assertEquals(DetectedGender.UNCERTAIN, FaceGenderBlurEngine.resolveHysteresisGender(0.47f, DetectedGender.WOMAN))
        assertEquals(DetectedGender.MAN, FaceGenderBlurEngine.resolveHysteresisGender(0.40f, DetectedGender.WOMAN))
        assertEquals(DetectedGender.MAN, FaceGenderBlurEngine.resolveHysteresisGender(0.47f, DetectedGender.MAN))
        assertEquals(DetectedGender.UNCERTAIN, FaceGenderBlurEngine.resolveHysteresisGender(0.53f, DetectedGender.MAN))
        assertEquals(DetectedGender.WOMAN, FaceGenderBlurEngine.resolveHysteresisGender(0.60f, DetectedGender.MAN))
        assertEquals(DetectedGender.UNCERTAIN, FaceGenderBlurEngine.resolveHysteresisGender(0.52f, DetectedGender.UNCERTAIN))

        // Verify aspect-ratio-preserving capture size never distorts portrait/landscape faces
        val (landW, landH) = FaceGenderBlurEngine.computeAspectPreservingSampleSize(1920, 1080)
        assertEquals(384, landW)
        assertEquals(216, landH)
        assertEquals(0, landW % 2)
        val (portW, portH) = FaceGenderBlurEngine.computeAspectPreservingSampleSize(720, 1280)
        assertEquals(216, portW)
        assertEquals(384, portH)
        assertEquals(0, portW % 2)

        // Verify duplicate overlapping ghost box on the same face is suppressed while adjacent opposite-gender face is kept
        val ghostDuplicateManOnWoman = TrackedFaceBlurRegion(99, 0.105f, 0.105f, 0.298f, 0.348f, DetectedGender.MAN, 0.62f)
        val rawWithGhost = listOf(woman, ghostDuplicateManOnWoman, man)
        val deduped = FaceGenderBlurEngine.suppressOverlappingRegions(rawWithGhost)
        assertEquals(listOf(1, 2), deduped.map { it.trackId })
        assertTrue(
            "Men blur must NOT blur the woman via a suppressed ghost duplicate box",
            FaceGenderBlurEngine.filterTargetMasks(rawWithGhost, isWomenBlurEnabled = false, isMenBlurEnabled = true)
                .map { it.trackId } == listOf(2)
        )
    }

    @Test
    fun `ml kit landmark signals distinguish male and female geometry and gender toggles never trigger full blur`() {
        // Male landmark geometry: broader square aspect, wider mouth/jaw relative to cheeks, longer midface/nose
        val maleLandmarks = MlKitLandmarkSignals(
            leftEye = PointF(120f, 120f),
            rightEye = PointF(180f, 120f),
            noseBase = PointF(150f, 174f),
            leftCheek = PointF(112f, 165f),
            rightCheek = PointF(188f, 165f),
            leftEar = PointF(76f, 150f),
            rightEar = PointF(224f, 150f),
            mouthLeft = PointF(116f, 206f),
            mouthRight = PointF(184f, 206f),
            mouthBottom = PointF(150f, 214f)
        )
        // Female landmark geometry: narrower tapered aspect, fuller cheek-to-ear proportion, shorter midface, fuller lips
        val femaleLandmarks = MlKitLandmarkSignals(
            leftEye = PointF(122f, 120f),
            rightEye = PointF(178f, 120f),
            noseBase = PointF(150f, 152f),
            leftCheek = PointF(104f, 158f),
            rightCheek = PointF(196f, 158f),
            leftEar = PointF(84f, 150f),
            rightEar = PointF(216f, 150f),
            mouthLeft = PointF(129f, 190f),
            mouthRight = PointF(171f, 190f),
            mouthBottom = PointF(150f, 202f)
        )
        val neutralClass = MlKitClassificationSignals(
            smilingProbability = 0.12f,
            leftEyeOpenProbability = 0.94f,
            rightEyeOpenProbability = 0.93f
        )

        val maleMorph = FaceGenderBlurEngine.extractLandmarkMorphometrics(
            landmarks = maleLandmarks,
            classification = neutralClass,
            boxWidth = 148f,
            boxHeight = 152f,
            headEulerAngleY = 2f
        )
        val femaleMorph = FaceGenderBlurEngine.extractLandmarkMorphometrics(
            landmarks = femaleLandmarks,
            classification = neutralClass,
            boxWidth = 118f,
            boxHeight = 156f,
            headEulerAngleY = 2f
        )
        assertTrue(maleMorph.hasStrongLandmarkGeometry)
        assertTrue(femaleMorph.hasStrongLandmarkGeometry)
        assertTrue("Male landmark jawToCheek (${maleMorph.jawToCheekRatio}) must exceed female (${femaleMorph.jawToCheekRatio})",
            maleMorph.jawToCheekRatio > femaleMorph.jawToCheekRatio + 0.08f)
        assertTrue("Female landmark lipFullness (${femaleMorph.lipFullnessRatio}) must exceed male (${maleMorph.lipFullnessRatio})",
            femaleMorph.lipFullnessRatio > maleMorph.lipFullnessRatio + 0.05f)
        assertTrue("Female landmark cheekToJawTaper (${femaleMorph.cheekToJawTaper}) must exceed male (${maleMorph.cheekToJawTaper})",
            femaleMorph.cheekToJawTaper > maleMorph.cheekToJawTaper + 0.10f)

        // Feed landmark-only morphometrics with neutral appearance baselines into OfflineGenderNeuralModel
        val malePred = OfflineGenderNeuralModel.predict(
            FaceGenderFeatureVector(
                jawToCheekRatio = maleMorph.jawToCheekRatio,
                chinWidthRatio = maleMorph.chinWidthRatio,
                browToEyeDistance = maleMorph.browToEyeDistance,
                browThicknessRatio = maleMorph.browThicknessRatio,
                eyeApertureRatio = maleMorph.eyeApertureRatio,
                lipFullnessRatio = maleMorph.lipFullnessRatio,
                noseWidthRatio = maleMorph.noseWidthRatio,
                faceAspectRatio = maleMorph.faceAspectRatio,
                cheekToJawTaper = maleMorph.cheekToJawTaper,
                chinBeardDarkness = 0.08f,
                chinStubbleTexture = 0.08f,
                mustacheDarkness = 0.08f,
                mustacheTexture = 0.06f,
                lipChromaticityBoost = 0.15f,
                eyebrowDarkContrast = 0.22f,
                eyeLashContrast = 0.14f,
                sideHairFraming = 0.25f,
                skinSmoothness = 0.0f
            )
        )
        val femalePred = OfflineGenderNeuralModel.predict(
            FaceGenderFeatureVector(
                jawToCheekRatio = femaleMorph.jawToCheekRatio,
                chinWidthRatio = femaleMorph.chinWidthRatio,
                browToEyeDistance = femaleMorph.browToEyeDistance,
                browThicknessRatio = femaleMorph.browThicknessRatio,
                eyeApertureRatio = femaleMorph.eyeApertureRatio,
                lipFullnessRatio = femaleMorph.lipFullnessRatio,
                noseWidthRatio = femaleMorph.noseWidthRatio,
                faceAspectRatio = femaleMorph.faceAspectRatio,
                cheekToJawTaper = femaleMorph.cheekToJawTaper,
                chinBeardDarkness = 0.02f,
                chinStubbleTexture = 0.0f,
                mustacheDarkness = 0.02f,
                mustacheTexture = 0.0f,
                lipChromaticityBoost = 0.35f,
                eyebrowDarkContrast = 0.14f,
                eyeLashContrast = 0.22f,
                sideHairFraming = 0.45f,
                skinSmoothness = 0.15f
            )
        )
        assertEquals("Male ML Kit landmarks must classify as MAN", DetectedGender.MAN, malePred.gender)
        assertEquals("Female ML Kit landmarks must classify as WOMAN", DetectedGender.WOMAN, femalePred.gender)

        // Exhaustive toggle transitions from every FaceBlurMode must NEVER produce FULL_BLUR
        for (startMode in FaceBlurMode.entries) {
            val afterWomenToggle = FaceBlurMode.fromGenderTogglesStrict(
                isWomenBlurEnabled = if (startMode.isFullFrameBlurEnabled) true else !startMode.isWomenBlurEnabled,
                isMenBlurEnabled = if (startMode.isFullFrameBlurEnabled) false else startMode.isMenBlurEnabled
            )
            val afterMenToggle = FaceBlurMode.fromGenderTogglesStrict(
                isWomenBlurEnabled = if (startMode.isFullFrameBlurEnabled) false else startMode.isWomenBlurEnabled,
                isMenBlurEnabled = if (startMode.isFullFrameBlurEnabled) true else !startMode.isMenBlurEnabled
            )
            assertFalse("Women toggle from $startMode must NEVER enable FULL_BLUR", afterWomenToggle.isFullFrameBlurEnabled)
            assertFalse("Men toggle from $startMode must NEVER enable FULL_BLUR", afterMenToggle.isFullFrameBlurEnabled)
        }
    }

    @Test
    fun `offline neural gender model distinguishes bearded male clean shaven male female and uncertain`() {
        val beardedMale = FaceGenderFeatureVector(
            jawToCheekRatio = 0.86f,
            chinWidthRatio = 0.54f,
            browToEyeDistance = 0.24f,
            browThicknessRatio = 0.15f,
            eyeApertureRatio = 0.18f,
            lipFullnessRatio = 0.19f,
            noseWidthRatio = 0.69f,
            faceAspectRatio = 0.94f,
            cheekToJawTaper = 1.09f,
            chinBeardDarkness = 0.28f,
            chinStubbleTexture = 0.42f,
            mustacheDarkness = 0.25f,
            mustacheTexture = 0.36f,
            lipChromaticityBoost = 0.05f,
            eyebrowDarkContrast = 0.36f,
            eyeLashContrast = 0.08f,
            sideHairFraming = 0.10f,
            skinSmoothness = -0.35f
        )
        val cleanShavenMale = FaceGenderFeatureVector(
            jawToCheekRatio = 0.87f,
            chinWidthRatio = 0.55f,
            browToEyeDistance = 0.23f,
            browThicknessRatio = 0.15f,
            eyeApertureRatio = 0.17f,
            lipFullnessRatio = 0.18f,
            noseWidthRatio = 0.70f,
            faceAspectRatio = 0.95f,
            cheekToJawTaper = 1.08f,
            chinBeardDarkness = 0.10f,
            chinStubbleTexture = 0.14f,
            mustacheDarkness = 0.09f,
            mustacheTexture = 0.10f,
            lipChromaticityBoost = 0.04f,
            eyebrowDarkContrast = 0.35f,
            eyeLashContrast = 0.08f,
            sideHairFraming = 0.08f,
            skinSmoothness = -0.10f
        )
        val female = FaceGenderFeatureVector(
            jawToCheekRatio = 0.69f,
            chinWidthRatio = 0.37f,
            browToEyeDistance = 0.37f,
            browThicknessRatio = 0.07f,
            eyeApertureRatio = 0.26f,
            lipFullnessRatio = 0.31f,
            noseWidthRatio = 0.51f,
            faceAspectRatio = 0.77f,
            cheekToJawTaper = 1.36f,
            chinBeardDarkness = 0.0f,
            chinStubbleTexture = -0.10f,
            mustacheDarkness = 0.0f,
            mustacheTexture = -0.08f,
            lipChromaticityBoost = 0.68f,
            eyebrowDarkContrast = 0.12f,
            eyeLashContrast = 0.29f,
            sideHairFraming = 0.85f,
            skinSmoothness = 0.42f
        )
        val neutral = FaceGenderFeatureVector(
            jawToCheekRatio = 0.78f,
            chinWidthRatio = 0.46f,
            browToEyeDistance = 0.30f,
            browThicknessRatio = 0.11f,
            eyeApertureRatio = 0.20f,
            lipFullnessRatio = 0.24f,
            noseWidthRatio = 0.60f,
            faceAspectRatio = 0.86f,
            cheekToJawTaper = 1.20f,
            chinBeardDarkness = 0.08f,
            chinStubbleTexture = 0.08f,
            mustacheDarkness = 0.08f,
            mustacheTexture = 0.06f,
            lipChromaticityBoost = 0.25f,
            eyebrowDarkContrast = 0.20f,
            eyeLashContrast = 0.16f,
            sideHairFraming = 0.35f,
            skinSmoothness = 0.0f
        )

        val beardedPred = OfflineGenderNeuralModel.predict(beardedMale)
        val cleanMalePred = OfflineGenderNeuralModel.predict(cleanShavenMale)
        val femalePred = OfflineGenderNeuralModel.predict(female)
        val neutralPred = OfflineGenderNeuralModel.predict(neutral)

        assertEquals(DetectedGender.MAN, beardedPred.gender)
        assertTrue("Expected strong male probability for bearded male, got ${beardedPred.probMan}", beardedPred.probMan > 0.70f)

        assertEquals(DetectedGender.MAN, cleanMalePred.gender)
        assertTrue("Expected male probability for clean-shaven male, got ${cleanMalePred.probMan}", cleanMalePred.probMan > 0.58f)

        assertEquals(DetectedGender.WOMAN, femalePred.gender)
        assertTrue("Expected strong female probability for female, got ${femalePred.probWoman}", femalePred.probWoman > 0.70f)

        assertEquals(DetectedGender.UNCERTAIN, neutralPred.gender)
    }

    @Test
    fun `download format resolver strictly separates MP3 audio and MP4 video candidates`() {
        val video720 = StreamCandidate(
            url = "https://rr1---sn.googlevideo.com/videoplayback?itag=22&mime=video%2Fmp4",
            mimeType = "video/mp4",
            isAudioOnly = false,
            heightPx = 720,
            qualityLabel = "720p"
        )
        val videoWebm = StreamCandidate(
            url = "https://rr1---sn.googlevideo.com/videoplayback?itag=43&mime=video%2Fwebm",
            mimeType = "video/webm",
            isAudioOnly = false,
            heightPx = 360,
            qualityLabel = "360p"
        )
        val hlsManifest = StreamCandidate(
            url = "https://manifest.googlevideo.com/api/manifest/hls_playlist/index.m3u8",
            mimeType = "application/x-mpegurl",
            isAudioOnly = false,
            heightPx = 720,
            qualityLabel = "HLS"
        )
        val audioM4a = StreamCandidate(
            url = "https://rr1---sn.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4",
            mimeType = "audio/mp4",
            isAudioOnly = true,
            qualityLabel = "M4A"
        )
        val audioMp3 = StreamCandidate(
            url = "https://cobalt.example.com/tunnel/track.mp3",
            mimeType = "audio/mpeg",
            isAudioOnly = true,
            qualityLabel = "MP3"
        )

        val mp3Plan = DownloadFormatResolver.selectCandidatesForFormat(
            wantAudio = true,
            preResolved = listOf(video720, audioM4a, hlsManifest),
            audioPool = listOf(audioMp3),
            videoPool = listOf(video720, videoWebm, hlsManifest),
            maxHeight = 720
        )
        assertTrue(mp3Plan.hls.isEmpty())
        assertEquals(listOf(audioM4a.url, audioMp3.url), mp3Plan.progressive.map { it.url })

        // Verify optional muxed MP4 fallback is only enabled when explicitly requested and zero audio tracks exist
        val noMuxedPlan = DownloadFormatResolver.selectCandidatesForFormat(
            wantAudio = true,
            preResolved = emptyList(),
            audioPool = emptyList(),
            videoPool = listOf(video720, videoWebm),
            maxHeight = 720,
            allowMuxedFallback = false
        )
        assertTrue(noMuxedPlan.progressive.isEmpty())

        val muxedFallbackPlan = DownloadFormatResolver.selectCandidatesForFormat(
            wantAudio = true,
            preResolved = emptyList(),
            audioPool = emptyList(),
            videoPool = listOf(video720, videoWebm),
            maxHeight = 720,
            allowMuxedFallback = true
        )
        assertEquals(listOf(video720.url, videoWebm.url), muxedFallbackPlan.progressive.map { it.url })

        val mp4Plan = DownloadFormatResolver.selectCandidatesForFormat(
            wantAudio = false,
            preResolved = listOf(audioM4a, videoWebm),
            audioPool = listOf(audioMp3, audioM4a),
            videoPool = listOf(video720, videoWebm, hlsManifest),
            maxHeight = 720
        )
        assertEquals(listOf(video720.url, videoWebm.url), mp4Plan.progressive.map { it.url })
        assertEquals(listOf(hlsManifest.url), mp4Plan.hls.map { it.url })
    }

    @Test
    fun `download format resolver sniffs container headers and aligns MIME and extension`() {
        // ID3 MP3 header
        val mp3Bytes = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x00)
        val mp3Res = DownloadFormatResolver.resolveFinalFormat(true, "audio/mp4", "application/octet-stream", mp3Bytes)
        assertEquals(MediaContainer.MP3, mp3Res.container)
        assertEquals("audio/mpeg", mp3Res.mimeType)
        assertEquals("mp3", mp3Res.extension)
        assertTrue(mp3Res.isAudio)

        // Conflicting URL/MIME candidates and non-media MIME types must be rejected
        assertFalse(
            DownloadFormatResolver.isAudioCandidate(
                StreamCandidate(
                    url = "https://rr1---sn.googlevideo.com/videoplayback?itag=18",
                    mimeType = "audio/mp4",
                    isAudioOnly = true
                )
            )
        )
        assertFalse(
            DownloadFormatResolver.isVideoCandidate(
                StreamCandidate(
                    url = "https://rr1---sn.googlevideo.com/videoplayback?itag=140",
                    mimeType = "video/mp4",
                    isAudioOnly = false
                )
            )
        )
        assertFalse(
            DownloadFormatResolver.isVideoCandidate(
                StreamCandidate(
                    url = "https://example.com/error",
                    mimeType = "text/html",
                    isAudioOnly = false
                )
            )
        )

        // ISO BMFF M4A ("ftypM4A ") is audio-only even if headers claim video/mp4
        val m4aFtypBytes = byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70, 0x4D, 0x34, 0x41, 0x20)
        val m4aRes = DownloadFormatResolver.resolveFinalFormat(true, "audio/mp4", "audio/mp4", m4aFtypBytes)
        assertEquals("audio/mp4", m4aRes.mimeType)
        assertEquals("m4a", m4aRes.extension)
        assertTrue(m4aRes.isAudio)

        val mislabeledM4aRes = DownloadFormatResolver.resolveFinalFormat(false, "video/mp4", "video/mp4", m4aFtypBytes)
        assertEquals("audio/mp4", mislabeledM4aRes.mimeType)
        assertEquals("m4a", mislabeledM4aRes.extension)
        assertTrue(mislabeledM4aRes.isAudio)

        // ISO BMFF video MP4 ("ftypisom") resolves to video/mp4 + .mp4
        val mp4FtypBytes = byteArrayOf(0x00, 0x00, 0x00, 0x20, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x6D)
        val mp4Res = DownloadFormatResolver.resolveFinalFormat(false, "video/mp4", "video/mp4", mp4FtypBytes)
        assertEquals("video/mp4", mp4Res.mimeType)
        assertEquals("mp4", mp4Res.extension)
        assertFalse(mp4Res.isAudio)

        // EBML WebM header must never be mislabeled as MP4/M4A
        val webmBytes = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x9F.toByte(), 0x42, 0x86.toByte(), 0x81.toByte())
        val webmAudioRes = DownloadFormatResolver.resolveFinalFormat(true, "audio/mp4", "audio/webm", webmBytes)
        assertEquals("audio/webm", webmAudioRes.mimeType)
        assertEquals("webm", webmAudioRes.extension)
        assertTrue(webmAudioRes.isAudio)

        val webmVideoRes = DownloadFormatResolver.resolveFinalFormat(false, "video/mp4", "video/webm", webmBytes)
        assertEquals("video/webm", webmVideoRes.mimeType)
        assertEquals("webm", webmVideoRes.extension)
        assertFalse(webmVideoRes.isAudio)

        // MPEG-TS sync byte (0x47 at 0 and 188) must map to video/mp2t + .ts
        val tsBytes = ByteArray(192)
        tsBytes[0] = 0x47
        tsBytes[188] = 0x47
        val tsRes = DownloadFormatResolver.resolveFinalFormat(false, "video/mp2t", "video/mp2t", tsBytes)
        assertEquals(MediaContainer.MPEG_TS, tsRes.container)
        assertEquals("video/mp2t", tsRes.mimeType)
        assertEquals("ts", tsRes.extension)
        assertFalse(tsRes.isAudio)

        // YouTube DASH M4A ("ftypdash" + "iso6") mislabeled as video/mp4 on an audio/mp4 candidate must resolve to M4A audio
        val dashM4aBytes = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            0x66, 0x74, 0x79, 0x70, // ftyp
            0x64, 0x61, 0x73, 0x68, // dash
            0x00, 0x00, 0x00, 0x00,
            0x69, 0x73, 0x6F, 0x36, // iso6
            0x6D, 0x70, 0x34, 0x31  // mp41
        )
        val dashM4aRes = DownloadFormatResolver.resolveFinalFormat(true, "audio/mp4", "video/mp4", dashM4aBytes)
        assertEquals(MediaContainer.MP4, dashM4aRes.container)
        assertEquals("audio/mp4", dashM4aRes.mimeType)
        assertEquals("m4a", dashM4aRes.extension)
        assertTrue(dashM4aRes.isAudio)

        // M4A with major brand "isom" and compatible brand "M4A " at offset 16 must resolve to M4A audio even with video/mp4 header
        val compatM4aBytes = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            0x66, 0x74, 0x79, 0x70, // ftyp
            0x69, 0x73, 0x6F, 0x6D, // isom
            0x00, 0x00, 0x00, 0x00,
            0x4D, 0x34, 0x41, 0x20, // M4A 
            0x6D, 0x70, 0x34, 0x32  // mp42
        )
        val compatM4aRes = DownloadFormatResolver.resolveFinalFormat(true, "video/mp4", "video/mp4", compatM4aBytes)
        assertEquals("audio/mp4", compatM4aRes.mimeType)
        assertEquals("m4a", compatM4aRes.extension)
        assertTrue(compatM4aRes.isAudio)

        // M4A binary served with audio/mpeg (MP3) Content-Type must resolve to audio/mp4 + .m4a (not mislabeled .mp3)
        val m4aWithMp3Header = DownloadFormatResolver.resolveFinalFormat(true, "audio/mpeg", "audio/mpeg", dashM4aBytes)
        assertEquals("audio/mp4", m4aWithMp3Header.mimeType)
        assertEquals("m4a", m4aWithMp3Header.extension)
        assertTrue(m4aWithMp3Header.isAudio)

        // Audio-only codec param on video/mp4 Content-Type must resolve to audio/mp4 + .m4a
        val codecAudioMp4 = DownloadFormatResolver.resolveFinalFormat(
            true,
            "audio/mp4",
            "video/mp4; codecs=\"mp4a.40.2\"",
            mp4FtypBytes
        )
        assertEquals("audio/mp4", codecAudioMp4.mimeType)
        assertEquals("m4a", codecAudioMp4.extension)
        assertTrue(codecAudioMp4.isAudio)

        // Raw ADTS AAC header (0xFF 0xF1) must sniff as MediaContainer.AAC -> audio/aac + .aac
        val adtsBytes = byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0x50, 0x80.toByte(), 0x02, 0x1F, 0xFC.toByte(), 0x00)
        val adtsRes = DownloadFormatResolver.resolveFinalFormat(true, "audio/mp4", "application/octet-stream", adtsBytes)
        assertEquals(MediaContainer.AAC, adtsRes.container)
        assertEquals("audio/aac", adtsRes.mimeType)
        assertEquals("aac", adtsRes.extension)
        assertTrue(adtsRes.isAudio)
    }

    @Test
    fun `audio stream preloader caches 500KB head in RAM, streams sliding windows, and fast-rejects 403 or HTML`() {
        val totalLen = 650 * 1024
        val audioPayload = ByteArray(totalLen) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        // Put ISO BMFF ftypM4A header at byte 0..11 so container sniffing verifies MP4/M4A
        val ftyp = byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70, 0x4D, 0x34, 0x41, 0x20)
        System.arraycopy(ftyp, 0, audioPayload, 0, ftyp.size)

        val audioHits = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio.m4a") { ex ->
            audioHits.incrementAndGet()
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                val parts = range.removePrefix("bytes=").split("-")
                val start = parts[0].toInt()
                val end = parts.getOrNull(1)?.toIntOrNull()?.coerceAtMost(totalLen - 1) ?: (totalLen - 1)
                val slice = audioPayload.copyOfRange(start, end + 1)
                ex.responseHeaders.add("Content-Type", "audio/mp4")
                ex.responseHeaders.add("Accept-Ranges", "bytes")
                ex.responseHeaders.add("Content-Range", "bytes $start-$end/$totalLen")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.responseHeaders.add("Content-Type", "audio/mp4")
                ex.sendResponseHeaders(200, audioPayload.size.toLong())
                ex.responseBody.use { it.write(audioPayload) }
            }
        }
        server.createContext("/blocked") { ex ->
            val msg = "Forbidden".toByteArray()
            ex.sendResponseHeaders(403, msg.size.toLong())
            ex.responseBody.use { it.write(msg) }
        }
        server.createContext("/html") { ex ->
            val html = "<!doctype html><html><body>Error</body></html>".repeat(20).toByteArray()
            ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
            ex.sendResponseHeaders(200, html.size.toLong())
            ex.responseBody.use { it.write(html) }
        }
        server.createContext("/small.mp3") { ex ->
            val small = ByteArray(12 * 1024) { 0x55 }
            small[0] = 0x49; small[1] = 0x44; small[2] = 0x33 // ID3
            ex.responseHeaders.add("Content-Type", "audio/mpeg")
            ex.sendResponseHeaders(200, small.size.toLong())
            ex.responseBody.use { it.write(small) }
        }
        server.start()

        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val client = OkHttpClient()

            // 1. 500KB Range head preload + RAM reads + sliding Range window reads
            val preload = AudioStreamPreloader.preloadHead(
                client = client,
                url = "$base/audio.m4a",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19"
            )
            assertTrue(preload.ok)
            assertFalse(preload.rejected)
            assertEquals(AudioStreamPreloader.PRELOAD_BUFFER_BYTES, preload.headBytes.size)
            assertEquals(totalLen.toLong(), preload.totalSize)
            assertEquals(MediaContainer.MP4, preload.sniffedContainer)
            assertTrue(preload.supportsRanges)
            assertEquals(1, audioHits.get())

            val ds = PrebufferedHttpMediaDataSource(
                client = client,
                url = "$base/audio.m4a",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19",
                headBytes = preload.headBytes,
                totalLength = preload.totalSize,
                windowBytes = 64 * 1024
            )
            assertEquals(totalLen.toLong(), ds.size)

            // Reading within 0..500KB hits RAM only -> zero extra HTTP requests
            val headRead = ByteArray(4096)
            assertEquals(4096, ds.readAt(128 * 1024L, headRead, 0, headRead.size))
            assertArrayEquals(audioPayload.copyOfRange(128 * 1024, 128 * 1024 + 4096), headRead)
            assertEquals(1, audioHits.get())

            // Reading past 500KB populates the sliding Range window and matches exact payload bytes
            val tailPos = 550 * 1024L
            val tailRead = ByteArray(4096)
            assertEquals(4096, ds.readAt(tailPos, tailRead, 0, tailRead.size))
            assertArrayEquals(audioPayload.copyOfRange(tailPos.toInt(), tailPos.toInt() + 4096), tailRead)
            assertEquals(2, audioHits.get())

            // Second read inside the same sliding window reuses window cache (still 2 HTTP hits)
            val tailRead2 = ByteArray(1024)
            assertEquals(1024, ds.readAt(tailPos + 4096L, tailRead2, 0, tailRead2.size))
            assertArrayEquals(audioPayload.copyOfRange(tailPos.toInt() + 4096, tailPos.toInt() + 5120), tailRead2)
            assertEquals(2, audioHits.get())
            ds.close()

            // 2. HTTP 403 fast-rejection
            val blocked = AudioStreamPreloader.preloadHead(client, "$base/blocked", "Android")
            assertFalse(blocked.ok)
            assertTrue(blocked.rejected)
            assertEquals(403, blocked.httpCode)

            // 3. HTML non-media fast-rejection
            val html = AudioStreamPreloader.preloadHead(client, "$base/html", "Android")
            assertFalse(html.ok)
            assertTrue(html.rejected)

            // 4. Complete small MP3 within 500KB (HTTP 200)
            val small = AudioStreamPreloader.preloadHead(client, "$base/small.mp3", "Android", mediaId = "small_1")
            assertTrue(small.ok)
            assertEquals(12 * 1024, small.headBytes.size)
            assertEquals(12 * 1024L, small.totalSize)
            assertEquals(MediaContainer.MP3, small.sniffedContainer)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `android audio buffer logger tracks 500KB RAM buffer hits and MP3 chunk header diagnostics`() {
        com.example.service.AndroidAudioBufferLogger.reset()

        com.example.service.AndroidAudioBufferLogger.recordPreloadReady(
            mediaId = "vid_mp3_01",
            url = "https://rr1---sn-test.googlevideo.com/videoplayback?itag=140",
            preloadedBytes = AudioStreamPreloader.PRELOAD_BUFFER_BYTES,
            totalBytes = 3_200_000L,
            httpCode = 206,
            contentType = "audio/mp4; codecs=\"mp4a.40.2\"",
            sniffedContainer = MediaContainer.MP4,
            supportsRanges = true,
            elapsedMs = 140L
        )
        com.example.service.AndroidAudioBufferLogger.recordRamBufferHit("vid_mp3_01", 0L, 32 * 1024)
        com.example.service.AndroidAudioBufferLogger.recordRamBufferHit("vid_mp3_01", 32 * 1024L, 64 * 1024)
        com.example.service.AndroidAudioBufferLogger.recordRangeWindowRead(
            mediaId = "vid_mp3_01",
            rangeStart = 512 * 1024L,
            rangeEnd = 1024 * 1024L - 1L,
            bytesRead = 512 * 1024,
            cacheHit = false,
            httpCode = 206,
            contentType = "audio/mp4",
            elapsedMs = 95L
        )
        com.example.service.AndroidAudioBufferLogger.recordRangeWindowRead(
            mediaId = "vid_mp3_01",
            rangeStart = 520 * 1024L,
            rangeEnd = 524 * 1024L - 1L,
            bytesRead = 4 * 1024,
            cacheHit = true
        )
        com.example.service.AndroidAudioBufferLogger.recordPreloadRejected(
            mediaId = "vid_mp3_01",
            url = "https://rr2---sn-blocked.googlevideo.com/videoplayback",
            httpCode = 403,
            contentType = "text/plain",
            reason = "HTTP 403",
            elapsedMs = 45L
        )
        com.example.service.AndroidAudioBufferLogger.recordMp3ChunkHeader(
            mediaId = "vid_mp3_01",
            sliceIndex = 1,
            rangeHeader = "bytes=0-2097151",
            httpCode = 206,
            rawContentType = "video/mp4; codecs=\"mp4a.40.2\"",
            candidateMime = "audio/mp4",
            contentRange = "bytes 0-2097151/3200000",
            contentLength = 2_097_152L,
            accepted = true
        )
        com.example.service.AndroidAudioBufferLogger.recordMp3FormatResolution(
            mediaId = "vid_mp3_01",
            sniffedContainer = MediaContainer.MP4,
            ftypMajorBrand = "dash",
            ftypCompatibleBrands = listOf("iso6", "M4A "),
            candidateMime = "audio/mp4",
            responseContentType = "video/mp4; codecs=\"mp4a.40.2\"",
            resolvedMime = "audio/mp4",
            resolvedExtension = "m4a",
            isAudio = true
        )

        val snap = com.example.service.AndroidAudioBufferLogger.snapshot.value
        assertEquals(2L, snap.preloadAttempts)
        assertEquals(1L, snap.preloadSuccesses)
        assertEquals(1L, snap.preloadRejections)
        assertEquals(50.0, snap.preloadHitRatePercent, 0.01)
        assertEquals(AudioStreamPreloader.PRELOAD_BUFFER_BYTES.toLong(), snap.totalPreloadedBytes)
        assertEquals(140L, snap.averagePreloadLatencyMs)
        assertEquals(140L, snap.p95PreloadLatencyMs)
        assertEquals(2L, snap.ramBufferHits)
        assertEquals(96 * 1024L, snap.ramBufferBytesServed)
        assertEquals(1L, snap.rangeWindowCacheHits)
        assertEquals(1L, snap.rangeWindowNetworkFetches)
        assertEquals(50.0, snap.ramHitRatioPercent, 0.01)
        assertEquals(1L, snap.mp3ChunkSuccessCount)
        assertEquals(0L, snap.mp3ChunkFailureCount)
        assertEquals(100.0, snap.mp3ChunkSuccessRatePercent, 0.01)
        assertEquals(1L, snap.mp3MimeMismatchCount)
        assertEquals("video/mp4; codecs=\"mp4a.40.2\"", snap.recentMp3ChunkHeaders.last().rawContentType)
        assertTrue(snap.recentFormatResolutions.last().mismatchCorrected)

        val report = com.example.service.AndroidAudioBufferLogger.formatDiagnosticReport()
        assertTrue(report.contains("preloadHitRate=50.0%"))
        assertTrue(report.contains("ramHits=2"))
        assertTrue(report.contains("mimeMismatchesCorrected=1"))
        assertTrue(report.contains("tuning=["))

        val recommendations = com.example.service.AndroidAudioBufferLogger.computeTuningRecommendations()
        assertTrue(recommendations.any { it.contains("Preload hit rate is 50%") })
        assertTrue(recommendations.any { it.contains("M4A/MP3 Content-Type mismatch") })

        val jsonText = com.example.service.AndroidAudioBufferLogger.exportJsonReport()
        val parsed = org.json.JSONObject(jsonText)
        assertEquals(AudioStreamPreloader.PRELOAD_BUFFER_BYTES, parsed.getInt("preloadBufferTargetBytes"))
        assertEquals(50.0, parsed.getJSONObject("summary").getDouble("preloadHitRatePercent"), 0.01)
        assertEquals(1, parsed.getJSONArray("recentMp3ChunkHeaders").length())
        assertEquals("download", parsed.getJSONArray("recentMp3ChunkHeaders").getJSONObject(0).getString("source"))
        assertTrue(parsed.getJSONArray("tuningRecommendations").length() >= 2)

        val appCtx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.example.service.AndroidAudioBufferLogger.attachContext(appCtx)
        val writtenFile = com.example.service.AndroidAudioBufferLogger.writeDiagnosticLogFile(appCtx)
        assertTrue(writtenFile.exists())
        val persisted = com.example.service.AndroidAudioBufferLogger.readPersistedDiagnosticLog(appCtx)
        assertNotNull(persisted)
        assertTrue(persisted!!.contains("preloadHitRatePercent"))
        assertTrue(persisted.contains("tuningRecommendations"))
    }

    @Test
    fun `extractDirectVideoId parses raw ids and watch shorts live youtu_be urls`() {
        val api = MediaApiClient()
        assertEquals("dQw4w9WgXcQ", api.extractDirectVideoId("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", api.extractDirectVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=12s"))
        assertEquals("dQw4w9WgXcQ", api.extractDirectVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", api.extractDirectVideoId("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", api.extractDirectVideoId("https://youtube.com/live/dQw4w9WgXcQ"))
        assertEquals(null, api.extractDirectVideoId("bangla new song 2026"))
    }

    @Test
    fun `admin config v2 json export strips secrets and preserves platform controls on restore`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.example.firebase.AdminControllerRepository(ctx)
        val original = com.example.firebase.AppControllerConfig(
            adminUid = "uid_secret_owner",
            adminEmail = "owner@example.com",
            promoTeamName = "TRICK A4IF",
            platformControls = com.example.firebase.PlatformControls(
                web = com.example.firebase.PlatformControlConfig(enabled = true, downloadsEnabled = false, mp3Enabled = true, aiEnabled = true, bannerMessage = "Web Banner"),
                androidApk = com.example.firebase.PlatformControlConfig(enabled = true, downloadsEnabled = true, mp3Enabled = false, aiEnabled = true, bannerMessage = "APK Banner"),
                windowsExe = com.example.firebase.PlatformControlConfig(enabled = false, downloadsEnabled = true, mp3Enabled = true, aiEnabled = false, bannerMessage = "EXE Paused")
            )
        )
        val exported = repo.exportConfigJson(original)
        assertFalse("Exported JSON must never include adminUid", exported.contains("uid_secret_owner"))
        assertFalse("Exported JSON must never include passwordSalt", exported.contains("passwordSalt"))
        assertFalse("Exported JSON must never include passwordHash", exported.contains("passwordHash"))
        assertTrue("Exported JSON must include schemaVersion 2", exported.contains("\"schemaVersion\": 2"))

        val baseCurrent = com.example.firebase.AppControllerConfig(
            adminUid = "keep_uid"
        )
        val restored = repo.parseImportedConfigJson(baseCurrent, exported).getOrThrow()
        assertEquals("keep_uid", restored.adminUid)
        assertEquals("TRICK A4IF", restored.promoTeamName)
        assertFalse(restored.platformControls.web.downloadsEnabled)
        assertFalse(restored.platformControls.androidApk.mp3Enabled)
        assertFalse(restored.platformControls.windowsExe.enabled)
        assertEquals("APK Banner", restored.platformControls.androidApk.bannerMessage)
    }

    @Test
    fun `prebuffered audio data source retries transient 503 window errors without dropping playback`() {
        val payload = ByteArray(1024 * 1024) { idx -> (idx % 251).toByte() }
        val rangeCalls = AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio.m4a") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range") ?: "bytes=0-1023"
            val match = Regex("bytes=(\\d+)-(\\d*)").find(range)!!
            val start = match.groupValues[1].toInt()
            val end = match.groupValues[2].toIntOrNull()?.coerceAtMost(payload.lastIndex) ?: payload.lastIndex
            // Fail the very first sliding-window read beyond the 500KB head buffer with transient HTTP 503
            if (start >= 512 * 1024 && rangeCalls.incrementAndGet() == 1) {
                exchange.sendResponseHeaders(503, -1)
                exchange.close()
                return@createContext
            }
            val slice = payload.copyOfRange(start, end + 1)
            exchange.responseHeaders.add("Content-Type", "audio/mp4")
            exchange.responseHeaders.add("Content-Range", "bytes $start-$end/${payload.size}")
            exchange.sendResponseHeaders(206, slice.size.toLong())
            exchange.responseBody.use { it.write(slice) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/audio.m4a"
            val head = payload.copyOfRange(0, AudioStreamPreloader.PRELOAD_BUFFER_BYTES)
            val ds = PrebufferedHttpMediaDataSource(
                client = OkHttpClient(),
                url = url,
                userAgent = "TestAgent/1.0",
                headBytes = head,
                totalLength = payload.size.toLong()
            )
            val out = ByteArray(4096)
            val readOffset = 600 * 1024L
            val bytesRead = ds.readAt(readOffset, out, 0, out.size)
            assertEquals(out.size, bytesRead)
            assertArrayEquals(payload.copyOfRange(readOffset.toInt(), readOffset.toInt() + out.size), out)
            assertTrue("Expected retry after transient 503", rangeCalls.get() >= 2)
            ds.close()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `free ai provider pool uses supported gemini 3_x models and tracks cooldowns cleanly`() {
        val client = com.example.data.AiAssistantClient()
        client.resetProviderHealthForTesting()
        val statuses = client.getFreeAiProviderStatuses()
        assertTrue("Expected at least 8 zero-key + optional providers", statuses.size >= 8)
        assertTrue(
            "Must never expose deprecated gemini-1.5 or gemini-2.0 models",
            statuses.none { it.model.contains("gemini-1.5", ignoreCase = true) || it.model.contains("gemini-2.0", ignoreCase = true) }
        )
        assertTrue(statuses.any { it.id == "firebase_ai" && it.model == com.example.data.AiAssistantClient.PRIMARY_GEMINI_MODEL })
        assertTrue(statuses.any { it.id == "firebase_ai_lite" && it.model == com.example.data.AiAssistantClient.FAST_GEMINI_MODEL })

        // Simulate HTTP 429 rate limit -> provider enters cooldown
        val now = System.currentTimeMillis()
        client.recordProviderOutcome("pollinations_openai", ok = false, httpCode = 429, error = "429 Too Many Requests", nowMs = now)
        assertTrue(client.isProviderCoolingDown("pollinations_openai", nowMs = now + 1000L))
        assertTrue(client.getCooldownRemainingSec("pollinations_openai", nowMs = now + 1000L) >= 50)

        val cooledStatus = client.getFreeAiProviderStatuses().first { it.id == "pollinations_openai" }
        assertTrue(cooledStatus.coolingDown)
        assertEquals(1, cooledStatus.failCount)

        // Successful call clears cooldown and records avg latency
        client.recordProviderOutcome("pollinations_openai", ok = true, latencyMs = 320L, nowMs = now + 2000L)
        assertFalse(client.isProviderCoolingDown("pollinations_openai", nowMs = now + 2000L))
        val recovered = client.getFreeAiProviderStatuses().first { it.id == "pollinations_openai" }
        assertFalse(recovered.coolingDown)
        assertEquals(320L, recovered.avgLatencyMs)
        assertEquals(1, recovered.okCount)
    }

    @Test
    fun `app update service supports private repo vercel proxy manifest and resolves relative download paths`() {
        assertTrue(
            com.example.data.AppUpdateService.isTrustedManifestEndpoint(
                com.example.data.AppUpdateService.DEFAULT_PROXY_MANIFEST_URL
            )
        )
        val resolvedApk = com.example.data.AppUpdateService.sanitizeDownloadUrl("/api/download/proxy?url=v1.token.sig")
        assertEquals(
            "${com.example.data.AppUpdateService.DEFAULT_PROXY_BASE_URL}/api/download/proxy?url=v1.token.sig",
            resolvedApk
        )
        val manifestJson = """
            {
              "ok": true,
              "manifest": {
                "appName": "TRICK A4IF TUBE",
                "version": "2.6.0",
                "versionCode": 26,
                "apkUrl": "/api/download/proxy?url=v1.apk.sig",
                "exeUrl": "/api/download/proxy?url=v1.exe.sig"
              }
            }
        """.trimIndent()
        val parsed = com.example.data.AppUpdateService.parseManifestJson(manifestJson)
        assertNotNull(parsed)
        assertEquals("2.6.0", parsed!!.version)
        assertEquals("${com.example.data.AppUpdateService.DEFAULT_PROXY_BASE_URL}/api/download/proxy?url=v1.apk.sig", parsed.apkUrl)
        assertEquals("${com.example.data.AppUpdateService.DEFAULT_PROXY_BASE_URL}/api/download/proxy?url=v1.exe.sig", parsed.exeUrl)
        assertEquals(null, com.example.data.AppUpdateService.sanitizeDownloadUrl("https://evil.example.com/malware.apk"))
    }

    @Test
    fun `feed pagination tracker prevents stale loadMore commits and preserves consecutive continuation tokens`() {
        val tracker = com.example.viewmodel.FeedPaginationTracker()

        val s1 = tracker.beginNewSession(
            isTrending = true,
            searchHint = null,
            sortOption = com.example.model.SearchSortOption.MOST_RELEVANT,
            isZoneBrowse = false,
            isRefresh = false
        )
        val page0Items = listOf(
            MediaItem(id = "vid00000001", title = "V1", channel = "C1", thumbnailUrl = ""),
            MediaItem(id = "vid00000002", title = "V2", channel = "C2", thumbnailUrl = "")
        )
        val initCommit = tracker.commitInitialPage(s1.sessionId, page0Items, "cont_token_p1", hasMore = true)
        assertTrue(initCommit.applied)
        assertEquals("cont_token_p1", tracker.currentContinuationToken())

        // First loadMore lease must receive cont_token_p1 and block duplicate concurrent loadMore calls
        val lease1 = tracker.tryBeginLoadMore()
        assertNotNull(lease1)
        assertEquals("cont_token_p1", lease1!!.continuationToken)
        assertEquals(1, lease1.nextPage)
        assertEquals("Duplicate concurrent loadMore must be rejected", null, tracker.tryBeginLoadMore())

        // Commit page 1 -> tracker updates continuation token to cont_token_p2
        val page1Items = listOf(MediaItem(id = "vid00000003", title = "V3", channel = "C3", thumbnailUrl = ""))
        val commit1 = tracker.commitLoadMorePage(lease1.sessionId, page1Items, "cont_token_p2", effectivePage = 1, hasMore = true)
        assertTrue(commit1.applied)
        assertEquals("cont_token_p2", tracker.currentContinuationToken())
        assertEquals(1, tracker.currentPage())

        // Start page 2 lease, then switch zone (new session s2) before page 2 finishes
        val lease2 = tracker.tryBeginLoadMore()
        assertNotNull(lease2)
        assertEquals("cont_token_p2", lease2!!.continuationToken)

        val s2 = tracker.beginNewSession(
            isTrending = false,
            searchHint = "islamic waz",
            sortOption = com.example.model.SearchSortOption.MOST_RELEVANT,
            isZoneBrowse = true,
            isRefresh = true
        )
        assertTrue("Initial launch seed must be positive for dynamic YouTube home feed", s1.refreshSeed > 0)
        assertEquals(s1.refreshSeed + 1, s2.refreshSeed)
        assertFalse(tracker.isSessionActive(lease2.sessionId))

        // Stale lease2 commit MUST be rejected so it never corrupts session s2
        val staleCommit = tracker.commitLoadMorePage(
            lease2.sessionId,
            listOf(MediaItem(id = "stale000001", title = "Stale", channel = "Old", thumbnailUrl = "")),
            "stale_token",
            effectivePage = 2,
            hasMore = true
        )
        assertFalse("Stale pagination commit from superseded session must be ignored", staleCommit.applied)
        assertEquals("", tracker.currentContinuationToken())
    }

    @Test
    fun `zone catalog fuzzy search matches misspelled queries and preserves Banglish YouTube results`() {
        val safety = com.example.model.SafetySettings()
        val items = listOf(
            MediaItem(
                id = "vid11111111",
                title = "Arijit Singh Best Romantic Song 2026",
                channel = "T-Series",
                thumbnailUrl = ""
            ),
            MediaItem(
                id = "vid22222222",
                title = "নতুন বাংলা নাটক ২০২৬ | Full Natok",
                channel = "Bangla Vision",
                thumbnailUrl = ""
            )
        )
        val fuzzyHits = com.example.util.ZoneCatalog.filterAndRankSearchResults(
            items = items,
            query = "arijet singh",
            safety = safety,
            activeZoneId = "explore",
            customTopicLock = ""
        )
        assertTrue("Misspelled query must still match Arijit Singh video", fuzzyHits.isNotEmpty())
        assertEquals("vid11111111", fuzzyHits.first().id)

        val banglishHits = com.example.util.ZoneCatalog.filterAndRankSearchResults(
            items = listOf(items[1]),
            query = "notun bangla natok",
            safety = safety,
            activeZoneId = "explore",
            customTopicLock = ""
        )
        assertEquals("Banglish query against Bangla title must not wipe YouTube results", 1, banglishHits.size)
    }

    @Test
    fun `cloudflare worker URL sanitizer enforces public HTTPS and blocks localhost or private hosts`() {
        assertEquals(
            "https://tricka4if-edge.example.workers.dev",
            MediaApiClient.sanitizeCloudflareWorkerUrl("https://tricka4if-edge.example.workers.dev/path?x=1")
        )
        assertEquals("", MediaApiClient.sanitizeCloudflareWorkerUrl("http://tricka4if-edge.example.workers.dev"))
        assertEquals("", MediaApiClient.sanitizeCloudflareWorkerUrl("https://localhost:8787"))
        assertEquals("", MediaApiClient.sanitizeCloudflareWorkerUrl("https://127.0.0.1/health"))
        assertEquals("", MediaApiClient.sanitizeCloudflareWorkerUrl("https://192.168.1.5/health"))
        assertEquals("", MediaApiClient.sanitizeCloudflareWorkerUrl("https://169.254.169.254/latest"))

        val api = MediaApiClient()
        assertEquals(MediaApiClient.DEFAULT_CLOUD_ORIGIN, api.getEffectiveCloudApiBase())
        api.configureCloudflareEdge("https://tricka4if-edge.example.workers.dev/", enabled = true)
        assertEquals("https://tricka4if-edge.example.workers.dev", api.getEffectiveCloudApiBase())
        api.configureCloudflareEdge("https://tricka4if-edge.example.workers.dev/", enabled = false)
        assertEquals(MediaApiClient.DEFAULT_CLOUD_ORIGIN, api.getEffectiveCloudApiBase())
    }

    @Test
    fun `feed pagination tracker deduplicates consecutive refreshes and rotates distinct related anchors`() {
        val tracker = com.example.viewmodel.FeedPaginationTracker()
        val initialBatch = (1..6).map { idx ->
            MediaItem(id = "vid0000000$idx", title = "Video $idx", channel = "Ch", thumbnailUrl = "")
        }
        tracker.recordPreviousFeedForRefresh(initialBatch)

        val refreshBatch = listOf(
            initialBatch[0],
            initialBatch[1],
            MediaItem(id = "new00000001", title = "Fresh 1", channel = "Ch", thumbnailUrl = ""),
            MediaItem(id = "new00000002", title = "Fresh 2", channel = "Ch", thumbnailUrl = ""),
            MediaItem(id = "new00000003", title = "Fresh 3", channel = "Ch", thumbnailUrl = ""),
            MediaItem(id = "new00000004", title = "Fresh 4", channel = "Ch", thumbnailUrl = "")
        )
        val filtered = tracker.filterFreshForRefresh(refreshBatch)
        assertEquals(4, filtered.size)
        assertTrue(filtered.all { it.id.startsWith("new") })

        val anchors1 = tracker.nextRelatedAnchors(initialBatch.map { it.id }, count = 3)
        val anchors2 = tracker.nextRelatedAnchors(initialBatch.map { it.id }, count = 3)
        assertEquals(3, anchors1.size)
        assertEquals(3, anchors2.size)
        assertTrue("Second related rotation must pick distinct anchor video IDs", anchors1.intersect(anchors2.toSet()).isEmpty())
    }

    @Test
    fun `ai assistant auto-rotating kernel cycles routes, rotates multi-key pools, and applies exponential cooldowns`() {
        val client = com.example.data.AiAssistantClient()
        client.resetProviderHealthForTesting()

        // 1. Multi-key CSV parsing & prefix auto-detection
        val pools = client.resolveKeyPoolsByPrefix(
            geminiKey = "AIzaSyPrimaryKey11111, gsk_routed_from_gemini_111",
            groqKey = "gsk_primary_groq_222, sk-or-v1-routed_openrouter_333",
            openRouterKey = "csk-routed_cerebras_444, hf_routed_hf_555"
        )
        assertEquals(listOf("AIzaSyPrimaryKey11111"), pools.gemini)
        assertEquals(listOf("gsk_routed_from_gemini_111", "gsk_primary_groq_222"), pools.groq)
        assertEquals(listOf("sk-or-v1-routed_openrouter_333"), pools.openRouter)
        assertEquals(listOf("csk-routed_cerebras_444"), pools.cerebras)
        assertEquals(listOf("hf_routed_hf_555"), pools.huggingFace)

        // Round-robin key rotation within multi-key pool
        assertEquals("gsk_routed_from_gemini_111", client.pickNextKey("groq", pools.groq))
        assertEquals("gsk_primary_groq_222", client.pickNextKey("groq", pools.groq))
        assertEquals("gsk_routed_from_gemini_111", client.pickNextKey("groq", pools.groq))

        // 2. Round-robin route scheduling rotates across consecutive calls in auto mode
        val nowMs = 1_700_000_000_000L
        val sched1 = client.scheduleKernelRoutes(preferredProvider = "auto", keys = pools, nowMs = nowMs)
        val sched2 = client.scheduleKernelRoutes(preferredProvider = "auto", keys = pools, nowMs = nowMs)
        assertEquals(sched1.rotationIndex + 1, sched2.rotationIndex)
        assertTrue(
            "Consecutive kernel schedules must rotate the lead zero-key Google route",
            sched1.orderedRoutes.first() != sched2.orderedRoutes.first()
        )
        assertTrue(sched1.orderedRoutes.contains("openrouter_gemma"))
        assertTrue(sched1.orderedRoutes.contains("pollinations_openai_v1"))
        assertEquals("pollinations_get", sched1.orderedRoutes.last())

        // 3. Exponential 429 cooldown backoff pushes failing route behind healthy routes
        client.recordProviderOutcome("firebase_ai", ok = false, httpCode = 429, error = "429", nowMs = nowMs)
        val cd1 = client.getCooldownRemainingSec("firebase_ai", nowMs)
        client.recordProviderOutcome("firebase_ai", ok = false, httpCode = 429, error = "429", nowMs = nowMs)
        val cd2 = client.getCooldownRemainingSec("firebase_ai", nowMs)
        assertTrue("Expected exponential 429 backoff (cd1=$cd1, cd2=$cd2)", cd1 >= 60 && cd2 > cd1)

        val schedAfterFail = client.scheduleKernelRoutes(preferredProvider = "auto", keys = pools, nowMs = nowMs + 1_000L)
        assertEquals("Healthy firebase_ai_lite must lead while firebase_ai cools down", "firebase_ai_lite", schedAfterFail.orderedRoutes.first())
        assertEquals("Cooling route must move to the back of the schedule", "firebase_ai", schedAfterFail.orderedRoutes.last())

        // 4. Kernel summary reports active healthy/total routes across all 4 zero-key ecosystems
        val summary = client.getKernelSummary(
            geminiKey = "AIzaSyPrimaryKey11111",
            groqKey = "gsk_primary_groq_222"
        )
        assertEquals("auto_rotating_kernel", summary.mode)
        assertTrue("Summary must count >= 18 ready routes", summary.totalRoutes >= 18)
        assertTrue(summary.rotationCursor >= 3)

        // 5. Zero-key schedule includes Google Gemini Gateway, OVHcloud Open-Source, OpenAI-Source, and HuggingFace Spaces
        val zeroKeyPools = client.resolveKeyPoolsByPrefix()
        val zeroSched = client.scheduleKernelRoutes(preferredProvider = "auto", keys = zeroKeyPools, nowMs = nowMs + 400_000L)
        assertTrue(zeroSched.orderedRoutes.contains("firebase_ai"))
        assertTrue(zeroSched.orderedRoutes.contains("pollinations_gemini"))
        assertTrue(zeroSched.orderedRoutes.contains("ovh_llama"))
        assertTrue(zeroSched.orderedRoutes.contains("pollinations_gen_openai"))
        assertTrue(zeroSched.orderedRoutes.contains("hf_space_qwen72b"))

        // 6. HuggingFace Gradio SSE response parser extracts both string and chat-tuple outputs cleanly
        val sseSimple = "event: generating\ndata: [\"...\"]\n\nevent: complete\ndata: [\"Hello from HF Space\"]\n\n"
        assertEquals("Hello from HF Space", client.extractGradioSseCompleteText(sseSimple))

        val sseChatTuple = "event: complete\ndata: [[[\"hi\",\"Tuple HF Answer\"]]]\n\n"
        assertEquals("Tuple HF Answer", client.extractGradioSseCompleteText(sseChatTuple))
    }

    @Test
    fun `ai assistant live zero-key discovery filters non-chat models and schedules dynamic routes`() {
        val client = com.example.data.AiAssistantClient()
        client.resetProviderHealthForTesting()

        val oaiPayload = """
            {
              "data": [
                {"id": "whisper-large-v3"},
                {"id": "flux-schnell-image"},
                {"id": "Qwen3-32B-Instruct"},
                {"id": "bge-m3-embed"},
                {"id": "Llama-4-Scout-17B"},
                {"id": "tts-1-hd"}
              ]
            }
        """.trimIndent()
        val parsedOai = client.parseDiscoveredChatModels(oaiPayload, maxCount = 5)
        assertEquals(listOf("Qwen3-32B-Instruct", "Llama-4-Scout-17B"), parsedOai)

        val arrPayload = """["gemini-flash-auto", "sdxl-turbo", {"name": "mistral-small-3.1"}, "audio-transcribe"]"""
        val parsedArr = client.parseDiscoveredChatModels(arrPayload, maxCount = 5)
        assertEquals(listOf("gemini-flash-auto", "mistral-small-3.1"), parsedArr)

        client.setDiscoveredModelsForTesting(
            pollinations = parsedArr,
            ovh = parsedOai
        )
        val sched = client.scheduleKernelRoutes(
            preferredProvider = "auto",
            keys = client.resolveKeyPoolsByPrefix()
        )
        assertTrue(sched.orderedRoutes.contains("ovh_auto_1"))
        assertTrue(sched.orderedRoutes.contains("ovh_auto_2"))
        assertTrue(sched.orderedRoutes.contains("pollinations_auto_1"))
        assertTrue(sched.orderedRoutes.contains("pollinations_auto_2"))

        val statuses = client.getFreeAiProviderStatuses()
        assertTrue(statuses.any { it.id == "ovh_auto_1" && it.model == "Qwen3-32B-Instruct" && !it.requiresKey && it.ready })
        assertTrue(statuses.any { it.id == "pollinations_auto_1" && it.model == "gemini-flash-auto" && !it.requiresKey && it.ready })
    }
}
