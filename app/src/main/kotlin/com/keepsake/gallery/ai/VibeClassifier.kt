package com.keepsake.gallery.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class DetectedLabel(
    val text: String,
    val confidence: Float,
)

data class VibeSignals(
    val faceCount: Int,
    val maxSmilingProbability: Float,
    val labels: List<DetectedLabel>,
    val relativePathOrBucket: String,
    val averageLuminance: Double,
    val isSuppressed: Boolean = false,
    val recognizedTextChars: Int = 0,
    val recognizedTextBlocks: Int = 0,
    val textAreaRatio: Float = 0f,
    val isPassportPhoto: Boolean = false,
    val hasCameraExif: Boolean = true,
    val sharpnessVariance: Double = VibeClassifier.DEFAULT_SHARPNESS_VARIANCE,
)

data class VibeClassificationResult(
    val aiTags: List<String>,
    val vibeScore: Float,
    val isVerifiedGoodVibe: Boolean,
    val disqualificationReason: String? = null,
    val isClutter: Boolean = false,
)

/**
 * Two-stage on-device classifier combining ML Kit Face Detection & Image Labeling
 * with a strict cross-verification gate to prevent non-memories from surfacing.
 */
class VibeClassifier : AutoCloseable {

    private val faceDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.10f)
            .build()
        FaceDetection.getClient(options)
    }

    private val accurateFaceDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.06f)
            .build()
        FaceDetection.getClient(options)
    }

    private val imageLabeler: ImageLabeler by lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.45f)
            .build()
        ImageLabeling.getClient(options)
    }

    private val textRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun classifyUri(
        context: Context,
        uri: Uri,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult = withContext(Dispatchers.Default) {
        val hasCameraExif = readHasCameraExif(context, uri)
        val stage1Bitmap = loadDownsampledBitmap(context, uri, STAGE1_BITMAP_DIMENSION)
            ?: return@withContext VibeClassificationResult(
                aiTags = emptyList(),
                vibeScore = 0f,
                isVerifiedGoodVibe = false,
                disqualificationReason = "Unable to decode bitmap",
            )

        try {
            val stage1Signals = runStage1(
                bitmap = stage1Bitmap,
                relativePathOrBucket = relativePathOrBucket,
                isSuppressed = isSuppressed,
                hasCameraExif = hasCameraExif,
            )

            // Early exit: skip OCR completely if folder, label, luminance, or passport already disqualifies
            if (hasStage1Disqualification(stage1Signals)) {
                return@withContext evaluateSignals(stage1Signals)
            }

            // Stage 2: Targeted OCR on a sharper 720px bitmap only for photos that passed Stage 1
            val ocrBitmap = loadDownsampledBitmap(context, uri, OCR_BITMAP_DIMENSION)
            val finalSignals = if (ocrBitmap != null) {
                try {
                    runOcrIntoSignals(ocrBitmap, stage1Signals)
                } finally {
                    if (!ocrBitmap.isRecycled) {
                        ocrBitmap.recycle()
                    }
                }
            } else {
                runOcrIntoSignals(stage1Bitmap, stage1Signals)
            }

            evaluateSignals(finalSignals)
        } finally {
            if (!stage1Bitmap.isRecycled) {
                stage1Bitmap.recycle()
            }
        }
    }

    suspend fun classifyBitmap(
        bitmap: Bitmap,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
        hasCameraExif: Boolean = true,
    ): VibeClassificationResult {
        val stage1Signals = runStage1(
            bitmap = bitmap,
            relativePathOrBucket = relativePathOrBucket,
            isSuppressed = isSuppressed,
            hasCameraExif = hasCameraExif,
        )
        if (hasStage1Disqualification(stage1Signals)) {
            return evaluateSignals(stage1Signals)
        }
        return evaluateSignals(runOcrIntoSignals(bitmap, stage1Signals))
    }

    /**
     * Pass-2 Audit (False-Positive Gate): re-checks accepted front-page photos using higher-res
     * 768px OCR and strict food/fruit/poster allowlist checks.
     */
    suspend fun auditAcceptedPhoto(
        context: Context,
        uri: Uri,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult = withContext(Dispatchers.Default) {
        val hasCameraExif = readHasCameraExif(context, uri)
        val stage1Bitmap = loadDownsampledBitmap(context, uri, STAGE1_BITMAP_DIMENSION)
            ?: return@withContext VibeClassificationResult(
                aiTags = emptyList(),
                vibeScore = 0f,
                isVerifiedGoodVibe = false,
                disqualificationReason = "Unable to decode bitmap",
                isClutter = true,
            )

        try {
            val stage1Signals = runStage1(
                bitmap = stage1Bitmap,
                relativePathOrBucket = relativePathOrBucket,
                isSuppressed = isSuppressed,
                hasCameraExif = hasCameraExif,
            )
            if (hasStage1Disqualification(stage1Signals)) {
                return@withContext evaluateSignals(stage1Signals)
            }

            val ocrBitmap = loadDownsampledBitmap(context, uri, AUDIT_OCR_DIMENSION)
            val finalSignals = if (ocrBitmap != null) {
                try {
                    runOcrIntoSignals(ocrBitmap, stage1Signals)
                } finally {
                    if (!ocrBitmap.isRecycled) ocrBitmap.recycle()
                }
            } else {
                runOcrIntoSignals(stage1Bitmap, stage1Signals)
            }
            evaluateSignals(finalSignals)
        } finally {
            if (!stage1Bitmap.isRecycled) stage1Bitmap.recycle()
        }
    }

    /**
     * Pass-2 Audit (False-Negative Rescue): re-checks rejected camera-EXIF photos at 640px using
     * FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE + animal/landscape allowlist checks.
     */
    suspend fun auditRejectedCameraPhoto(
        context: Context,
        uri: Uri,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult? = withContext(Dispatchers.Default) {
        if (isSuppressed) return@withContext null
        val hasCameraExif = readHasCameraExif(context, uri)
        if (!hasCameraExif) return@withContext null

        val rescueBitmap = loadDownsampledBitmap(context, uri, AUDIT_RESCUE_DIMENSION)
            ?: return@withContext null

        try {
            val stage1Signals = runStage1(
                bitmap = rescueBitmap,
                relativePathOrBucket = relativePathOrBucket,
                isSuppressed = false,
                hasCameraExif = true,
                detector = accurateFaceDetector,
            )
            if (hasStage1Disqualification(stage1Signals)) {
                return@withContext evaluateSignals(stage1Signals)
            }

            val ocrBitmap = loadDownsampledBitmap(context, uri, AUDIT_OCR_DIMENSION)
            val finalSignals = if (ocrBitmap != null) {
                try {
                    runOcrIntoSignals(ocrBitmap, stage1Signals)
                } finally {
                    if (!ocrBitmap.isRecycled) ocrBitmap.recycle()
                }
            } else {
                runOcrIntoSignals(rescueBitmap, stage1Signals)
            }
            evaluateSignals(finalSignals)
        } finally {
            if (!rescueBitmap.isRecycled) rescueBitmap.recycle()
        }
    }

    /**
     * High-accuracy refinement evaluation (PERFORMANCE_MODE_ACCURATE at 640px + 768px OCR +
     * sharpness/luminance check) used by VibeRefinementWorker.
     */
    suspend fun evaluateForRefinement(
        context: Context,
        uri: Uri,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult = withContext(Dispatchers.Default) {
        if (isSuppressed) {
            return@withContext VibeClassificationResult(
                aiTags = emptyList(),
                vibeScore = 0f,
                isVerifiedGoodVibe = false,
                disqualificationReason = "Suppressed by user",
                isClutter = true,
            )
        }
        val hasCameraExif = readHasCameraExif(context, uri)
        val refineBitmap = loadDownsampledBitmap(context, uri, AUDIT_RESCUE_DIMENSION)
            ?: return@withContext VibeClassificationResult(
                aiTags = emptyList(),
                vibeScore = 0f,
                isVerifiedGoodVibe = false,
                disqualificationReason = "Unable to decode bitmap",
                isClutter = true,
            )

        try {
            val stage1Signals = runStage1(
                bitmap = refineBitmap,
                relativePathOrBucket = relativePathOrBucket,
                isSuppressed = false,
                hasCameraExif = hasCameraExif,
                detector = accurateFaceDetector,
            )
            if (hasStage1Disqualification(stage1Signals)) {
                return@withContext evaluateSignals(stage1Signals)
            }

            val ocrBitmap = loadDownsampledBitmap(context, uri, AUDIT_OCR_DIMENSION)
            val finalSignals = if (ocrBitmap != null) {
                try {
                    runOcrIntoSignals(ocrBitmap, stage1Signals)
                } finally {
                    if (!ocrBitmap.isRecycled) ocrBitmap.recycle()
                }
            } else {
                runOcrIntoSignals(refineBitmap, stage1Signals)
            }
            evaluateSignals(finalSignals)
        } finally {
            if (!refineBitmap.isRecycled) refineBitmap.recycle()
        }
    }

    private suspend fun runStage1(
        bitmap: Bitmap,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
        hasCameraExif: Boolean,
        detector: FaceDetector = faceDetector,
    ): VibeSignals = coroutineScope {
        val image = InputImage.fromBitmap(bitmap, 0)
        val facesDeferred = async { awaitTask(detector.process(image)) }
        val labelsDeferred = async { awaitTask(imageLabeler.process(image)) }

        val faces = facesDeferred.await()
        val rawLabels = labelsDeferred.await()

        val maxSmile = faces.mapNotNull { it.smilingProbability }
            .filter { it >= 0f }
            .maxOrNull() ?: -1f

        val detectedLabels = rawLabels.map { DetectedLabel(it.text, it.confidence) }
        val avgLuminance = computeAverageLuminance(bitmap)
        val sharpness = computeSharpnessVariance(bitmap)
        val passportFlag = isLikelyPassportPhoto(bitmap, faces)

        VibeSignals(
            faceCount = faces.size,
            maxSmilingProbability = maxSmile,
            labels = detectedLabels,
            relativePathOrBucket = relativePathOrBucket,
            averageLuminance = avgLuminance,
            isSuppressed = isSuppressed,
            isPassportPhoto = passportFlag,
            hasCameraExif = hasCameraExif,
            sharpnessVariance = sharpness,
        )
    }

    private suspend fun runOcrIntoSignals(
        bitmap: Bitmap,
        baseSignals: VibeSignals,
    ): VibeSignals {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = runCatching { awaitTask(textRecognizer.process(image)) }.getOrNull()

        val imageArea = (bitmap.width * bitmap.height).coerceAtLeast(1).toFloat()
        val textChars = visionText?.text?.count { !it.isWhitespace() } ?: 0
        val textBlocks = visionText?.textBlocks?.size ?: 0
        val textBoxArea = visionText?.textBlocks?.sumOf { block ->
            val box = block.boundingBox ?: return@sumOf 0
            (box.width().coerceAtLeast(0) * box.height().coerceAtLeast(0))
        } ?: 0
        val textAreaRatio = (textBoxArea.toFloat() / imageArea).coerceIn(0f, 1f)

        return baseSignals.copy(
            recognizedTextChars = textChars,
            recognizedTextBlocks = textBlocks,
            textAreaRatio = textAreaRatio,
        )
    }

    override fun close() {
        runCatching { faceDetector.close() }
        runCatching { accurateFaceDetector.close() }
        runCatching { imageLabeler.close() }
        runCatching { textRecognizer.close() }
    }

    companion object {
        const val STAGE1_BITMAP_DIMENSION = 384
        const val OCR_BITMAP_DIMENSION = 720
        const val AUDIT_OCR_DIMENSION = 768
        const val AUDIT_RESCUE_DIMENSION = 640
        const val MAX_BITMAP_DIMENSION = STAGE1_BITMAP_DIMENSION
        const val MIN_LABEL_CONFIDENCE = 0.65f
        const val ANIMAL_ALLOWLIST_CONFIDENCE = 0.72f
        const val LANDSCAPE_ALLOWLIST_CONFIDENCE = 0.75f
        const val DISQUALIFIED_LABEL_MIN_CONFIDENCE = 0.55f
        const val MIN_SMILE_PROBABILITY = 0.70f
        const val VERIFIED_VIBE_THRESHOLD = 0.65f
        const val MIN_LUMINANCE = 18.0
        const val MAX_LUMINANCE = 245.0
        const val DEFAULT_SHARPNESS_VARIANCE = 150.0
        const val BLURRY_SHARPNESS_THRESHOLD = 25.0
        const val SEVERE_BLUR_THRESHOLD = 10.0
        const val CRISP_SHARPNESS_THRESHOLD = 120.0
        const val MAX_TEXT_CHARS = 10
        const val MAX_TEXT_CHARS_NO_EXIF = 5
        const val MAX_TEXT_BLOCKS = 2
        const val MAX_TEXT_AREA_RATIO = 0.04f
        const val PASSPORT_UNIFORM_STDDEV_THRESHOLD = 18.0

        private val DISQUALIFIED_FOLDER_KEYWORDS = listOf(
            "screenshots",
            "screenshot",
            "whatsapp documents",
            "screenrecords",
            "screen_records",
            "screen records",
            "screenrecordings",
        )

        private val DISQUALIFIED_LABEL_KEYWORDS = listOf(
            "screenshot",
            "text",
            "document",
            "note",
            "receipt",
            "paper",
            "diagram",
            "whiteboard",
            "blackboard",
            "poster",
            "plant",
            "houseplant",
            "book",
            "handwriting",
            "menu",
            "font",
            "monitor",
            "computer",
            "laptop",
            "screen",
            "display",
            "television",
            "keyboard",
            "electronics",
            "graphic design",
            "illustration",
            "cartoon",
            "drawing",
            "flyer",
            "brochure",
            "magazine",
            "newspaper",
            "invitation",
            "greeting card",
            "signage",
            "banner",
            "calligraphy",
            "advertisement",
        )

        private val NON_FACE_DISQUALIFIED_LABEL_KEYWORDS = listOf(
            "fruit",
            "food",
            "vegetable",
            "dish",
            "meal",
            "drink",
            "beverage",
            "flower",
            "plant",
            "houseplant",
            "product",
            "toy",
            "poster",
            "advertisement",
            "screenshot",
            "text",
            "document",
            "monitor",
            "invitation",
            "produce",
            "snack",
            "dessert",
        )

        private val STRICT_ANIMAL_ALLOWLIST_KEYWORDS = listOf(
            "dog",
            "cat",
            "pet",
            "bird",
            "wildlife",
            "animal",
            "puppy",
            "kitten",
        )

        private val STRICT_LANDSCAPE_ALLOWLIST_KEYWORDS = listOf(
            "mountain",
            "beach",
            "sunset",
            "ocean",
            "forest",
            "valley",
            "landscape",
            "sunrise",
            "sea",
            "lake",
            "river",
            "coast",
            "nature",
        )

        private val PEOPLE_KEYWORDS = listOf(
            "person",
            "people",
            "human",
            "face",
            "portrait",
            "selfie",
            "crowd",
            "family",
            "child",
            "baby",
        )

        private val ANIMAL_KEYWORDS = listOf(
            "animal",
            "dog",
            "cat",
            "pet",
            "bird",
            "wildlife",
            "puppy",
            "kitten",
            "horse",
            "fish",
        )

        private val LANDSCAPE_KEYWORDS = listOf(
            "beach",
            "mountain",
            "sunset",
            "sunrise",
            "sky",
            "nature",
            "water",
            "forest",
            "ocean",
            "sea",
            "lake",
            "river",
            "valley",
            "landscape",
            "outdoor",
            "coast",
            "cloud",
        )

        private val ABSTRACT_KEYWORDS = listOf(
            "art",
            "pattern",
            "architecture",
            "minimal",
            "symmetry",
            "texture",
            "design",
            "geometric",
            "building",
            "monochrome",
        )

        private val HAPPY_BOOST_KEYWORDS = listOf(
            "celebration",
            "vacation",
            "pet",
            "dog",
            "cat",
            "fun",
            "party",
            "holiday",
            "festival",
            "travel",
            "picnic",
            "smile",
            "concert",
        )

        /**
         * Pure Stage 1 + Stage 2 cross-verification evaluation.
         */
        fun evaluateSignals(signals: VibeSignals): VibeClassificationResult {
            val tags = LinkedHashSet<String>()
            var vibeScore = 0f

            // Stage 1A: Face Detection signals
            val hasConfirmedFace = signals.faceCount >= 1
            if (signals.faceCount == 1) {
                tags.add("Solo")
                tags.add("People")
                vibeScore = max(vibeScore, VERIFIED_VIBE_THRESHOLD)
            } else if (signals.faceCount >= 2) {
                tags.add("Friends")
                tags.add("People")
                vibeScore = max(vibeScore, VERIFIED_VIBE_THRESHOLD)
            }

            if (signals.maxSmilingProbability >= MIN_SMILE_PROBABILITY) {
                val smileBoost = (0.72f + (signals.maxSmilingProbability - MIN_SMILE_PROBABILITY) * 0.85f)
                    .coerceIn(0.72f, 0.98f)
                vibeScore = max(vibeScore, smileBoost)
                tags.add("Happy")
            } else if (signals.maxSmilingProbability >= 0.40f) {
                vibeScore = max(vibeScore, signals.maxSmilingProbability * 0.75f)
            }

            // Stage 1B: Strict Allowlist & Image Labeling signals
            val hasConfirmedAnimal = signals.labels.any { lbl ->
                lbl.confidence >= ANIMAL_ALLOWLIST_CONFIDENCE &&
                    STRICT_ANIMAL_ALLOWLIST_KEYWORDS.any { lbl.text.lowercase(Locale.US).contains(it) }
            }
            val hasConfirmedLandscape = signals.labels.any { lbl ->
                lbl.confidence >= LANDSCAPE_ALLOWLIST_CONFIDENCE &&
                    STRICT_LANDSCAPE_ALLOWLIST_KEYWORDS.any { lbl.text.lowercase(Locale.US).contains(it) }
            }

            val confidentLabels = signals.labels.filter { it.confidence >= MIN_LABEL_CONFIDENCE }
            for (label in confidentLabels) {
                val lower = label.text.lowercase(Locale.US)
                if (PEOPLE_KEYWORDS.any { lower.contains(it) } && hasConfirmedFace) {
                    tags.add("People")
                }
                if (label.confidence >= ANIMAL_ALLOWLIST_CONFIDENCE &&
                    STRICT_ANIMAL_ALLOWLIST_KEYWORDS.any { lower.contains(it) }
                ) {
                    tags.add("Animals")
                    vibeScore = max(vibeScore, min(0.76f, label.confidence * 0.92f))
                }
                if (label.confidence >= LANDSCAPE_ALLOWLIST_CONFIDENCE &&
                    STRICT_LANDSCAPE_ALLOWLIST_KEYWORDS.any { lower.contains(it) }
                ) {
                    tags.add("Landscape")
                    vibeScore = max(vibeScore, min(0.74f, label.confidence * 0.88f))
                }
                if (ABSTRACT_KEYWORDS.any { lower.contains(it) }) {
                    tags.add("Abstract")
                    vibeScore = max(vibeScore, min(0.50f, label.confidence * 0.6f))
                }
                if (HAPPY_BOOST_KEYWORDS.any { lower.contains(it) } &&
                    (hasConfirmedFace || hasConfirmedAnimal || hasConfirmedLandscape)
                ) {
                    val sceneBoost = (0.65f + (label.confidence - MIN_LABEL_CONFIDENCE) * 0.80f)
                        .coerceIn(0.65f, 0.95f)
                    vibeScore = max(vibeScore, sceneBoost)
                    tags.add("Happy")
                }
            }

            // Stage 2: Cross-Verification Gate (Strict allowlist + disqualify non-memories & poor exposure)
            val pathLower = signals.relativePathOrBucket.lowercase(Locale.US)
            val disqualifiedFolder = DISQUALIFIED_FOLDER_KEYWORDS.firstOrNull { pathLower.contains(it) }
            val disqualifiedLabel = signals.labels
                .filter { it.confidence >= DISQUALIFIED_LABEL_MIN_CONFIDENCE }
                .firstOrNull { lbl ->
                    val lower = lbl.text.lowercase(Locale.US)
                    DISQUALIFIED_LABEL_KEYWORDS.any { lower.contains(it) }
                }
            val nonFaceDisqualifiedLabel = if (!hasConfirmedFace) {
                signals.labels
                    .filter { it.confidence >= DISQUALIFIED_LABEL_MIN_CONFIDENCE }
                    .firstOrNull { lbl ->
                        val lower = lbl.text.lowercase(Locale.US)
                        NON_FACE_DISQUALIFIED_LABEL_KEYWORDS.any { lower.contains(it) }
                    }
            } else {
                null
            }

            val passesAllowlist = hasConfirmedFace || hasConfirmedAnimal || hasConfirmedLandscape

            val hasPosterOrTextClutter = signals.recognizedTextChars >= MAX_TEXT_CHARS ||
                signals.recognizedTextBlocks >= MAX_TEXT_BLOCKS ||
                signals.textAreaRatio >= MAX_TEXT_AREA_RATIO ||
                (!signals.hasCameraExif && signals.recognizedTextChars >= MAX_TEXT_CHARS_NO_EXIF)

            val badLuminanceReason = when {
                signals.averageLuminance < MIN_LUMINANCE -> "Pitch dark frame (luminance=${signals.averageLuminance.toInt()})"
                signals.averageLuminance > MAX_LUMINANCE -> "Overexposed frame (luminance=${signals.averageLuminance.toInt()})"
                else -> null
            }

            val disqualificationReason = when {
                signals.isSuppressed -> "Suppressed by user"
                disqualifiedFolder != null -> "Non-memory folder ($disqualifiedFolder)"
                hasPosterOrTextClutter -> "Text/poster clutter (chars=${signals.recognizedTextChars}, blocks=${signals.recognizedTextBlocks})"
                signals.isPassportPhoto -> "Passport/ID portrait"
                disqualifiedLabel != null -> "Non-memory content (${disqualifiedLabel.text})"
                nonFaceDisqualifiedLabel != null -> "Non-memory object/food (${nonFaceDisqualifiedLabel.text})"
                !passesAllowlist -> "Not a people, animal, or landscape memory"
                badLuminanceReason != null -> badLuminanceReason
                else -> null
            }

            val isDisqualified = disqualificationReason != null
            if (isDisqualified) {
                tags.remove("Happy")
                tags.remove("People")
                tags.remove("Solo")
                tags.remove("Friends")
                tags.remove("Animals")
                tags.remove("Landscape")
            } else {
                // Sharpness / Laplacian variance adjustment: penalize blurry pocket shots, boost crisp candids
                if (signals.sharpnessVariance < SEVERE_BLUR_THRESHOLD) {
                    vibeScore = (vibeScore * 0.65f).coerceAtMost(0.55f)
                } else if (signals.sharpnessVariance < BLURRY_SHARPNESS_THRESHOLD) {
                    vibeScore = (vibeScore * 0.78f).coerceAtMost(0.62f)
                } else if (signals.sharpnessVariance >= CRISP_SHARPNESS_THRESHOLD &&
                    (hasConfirmedFace || signals.maxSmilingProbability >= MIN_SMILE_PROBABILITY) &&
                    signals.averageLuminance in 45.0..225.0
                ) {
                    vibeScore = (vibeScore + 0.04f).coerceAtMost(0.99f)
                }
            }

            val verified = !isDisqualified && vibeScore >= VERIFIED_VIBE_THRESHOLD

            return VibeClassificationResult(
                aiTags = tags.toList(),
                vibeScore = if (isDisqualified) min(vibeScore, 0.25f) else vibeScore,
                isVerifiedGoodVibe = verified,
                disqualificationReason = disqualificationReason,
                isClutter = isDisqualified,
            )
        }

        fun hasStage1Disqualification(signals: VibeSignals): Boolean {
            if (signals.isSuppressed || signals.isPassportPhoto) return true
            val pathLower = signals.relativePathOrBucket.lowercase(Locale.US)
            if (DISQUALIFIED_FOLDER_KEYWORDS.any { pathLower.contains(it) }) return true
            val hasBadLabel = signals.labels
                .filter { it.confidence >= DISQUALIFIED_LABEL_MIN_CONFIDENCE }
                .any { lbl ->
                    val lower = lbl.text.lowercase(Locale.US)
                    DISQUALIFIED_LABEL_KEYWORDS.any { lower.contains(it) } ||
                        (signals.faceCount == 0 && NON_FACE_DISQUALIFIED_LABEL_KEYWORDS.any { lower.contains(it) })
                }
            if (hasBadLabel) return true

            val hasConfirmedFace = signals.faceCount >= 1
            val hasConfirmedAnimal = signals.labels.any { lbl ->
                lbl.confidence >= ANIMAL_ALLOWLIST_CONFIDENCE &&
                    STRICT_ANIMAL_ALLOWLIST_KEYWORDS.any { lbl.text.lowercase(Locale.US).contains(it) }
            }
            val hasConfirmedLandscape = signals.labels.any { lbl ->
                lbl.confidence >= LANDSCAPE_ALLOWLIST_CONFIDENCE &&
                    STRICT_LANDSCAPE_ALLOWLIST_KEYWORDS.any { lbl.text.lowercase(Locale.US).contains(it) }
            }
            if (!hasConfirmedFace && !hasConfirmedAnimal && !hasConfirmedLandscape) return true

            return signals.averageLuminance < MIN_LUMINANCE || signals.averageLuminance > MAX_LUMINANCE
        }

        fun readHasCameraExif(context: Context, uri: Uri): Boolean {
            return try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                    !make.isNullOrBlank() || !model.isNullOrBlank()
                } ?: false
            } catch (_: Exception) {
                false
            }
        }

        fun isLikelyPassportPhoto(bitmap: Bitmap, faces: List<Face>): Boolean {
            if (faces.size != 1 || bitmap.width <= 0 || bitmap.height <= 0) return false
            val face = faces.first()
            val box = face.boundingBox
            val widthRatio = box.width().toFloat() / bitmap.width.toFloat()
            val areaRatio = (box.width().toFloat() * box.height().toFloat()) /
                (bitmap.width.toFloat() * bitmap.height.toFloat())
            val centerXRatio = box.exactCenterX() / bitmap.width.toFloat()

            val geometryMatches = isLikelyPassportGeometry(
                faceCount = faces.size,
                centerXRatio = centerXRatio,
                headEulerAngleY = face.headEulerAngleY,
                headEulerAngleZ = face.headEulerAngleZ,
                faceWidthRatio = widthRatio,
                faceAreaRatio = areaRatio,
            )
            if (!geometryMatches) return false

            val borderStdDev = computeBorderColorStdDev(bitmap)
            return borderStdDev < PASSPORT_UNIFORM_STDDEV_THRESHOLD
        }

        fun isLikelyPassportGeometry(
            faceCount: Int,
            centerXRatio: Float,
            headEulerAngleY: Float,
            headEulerAngleZ: Float,
            faceWidthRatio: Float,
            faceAreaRatio: Float,
        ): Boolean {
            if (faceCount != 1) return false
            val centered = centerXRatio in 0.35f..0.65f
            val straightOn = abs(headEulerAngleY) < 12f && abs(headEulerAngleZ) < 12f
            val idProportion = faceWidthRatio >= 0.28f || faceAreaRatio >= 0.12f
            return centered && straightOn && idProportion
        }

        fun computeBorderColorStdDev(bitmap: Bitmap): Double {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 4 || h <= 4) return 0.0

            val pixels = ArrayList<Int>(128)
            val topYMax = max(1, (h * 0.08f).toInt())
            val cornerYMax = max(1, (h * 0.28f).toInt())
            val leftXMax = max(1, (w * 0.18f).toInt())
            val rightXMin = min(w - 1, (w * 0.82f).toInt())
            val stepX = max(1, w / 24)
            val stepY = max(1, h / 24)

            // Top edge
            var y = 0
            while (y < topYMax) {
                var x = 0
                while (x < w) {
                    pixels.add(bitmap.getPixel(x, y))
                    x += stepX
                }
                y += stepY
            }
            // Top-left & top-right edges
            y = topYMax
            while (y < cornerYMax) {
                var x = 0
                while (x < leftXMax) {
                    pixels.add(bitmap.getPixel(x, y))
                    x += stepX
                }
                x = rightXMin
                while (x < w) {
                    pixels.add(bitmap.getPixel(x, y))
                    x += stepX
                }
                y += stepY
            }

            if (pixels.isEmpty()) return 0.0
            var sumR = 0.0
            var sumG = 0.0
            var sumB = 0.0
            for (p in pixels) {
                sumR += (p shr 16) and 0xFF
                sumG += (p shr 8) and 0xFF
                sumB += p and 0xFF
            }
            val n = pixels.size.toDouble()
            val meanR = sumR / n
            val meanG = sumG / n
            val meanB = sumB / n

            var sqDiffSum = 0.0
            for (p in pixels) {
                val dr = ((p shr 16) and 0xFF) - meanR
                val dg = ((p shr 8) and 0xFF) - meanG
                val db = (p and 0xFF) - meanB
                sqDiffSum += (dr * dr + dg * dg + db * db) / 3.0
            }
            return sqrt(sqDiffSum / n)
        }

        fun computeAverageLuminance(bitmap: Bitmap): Double {
            val width = bitmap.width
            val height = bitmap.height
            if (width <= 0 || height <= 0) return 128.0

            val stepX = max(1, width / 32)
            val stepY = max(1, height / 32)
            var sum = 0.0
            var count = 0

            var y = 0
            while (y < height) {
                var x = 0
                while (x < width) {
                    val pixel = bitmap.getPixel(x, y)
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    sum += (0.299 * r + 0.587 * g + 0.114 * b)
                    count++
                    x += stepX
                }
                y += stepY
            }
            return if (count > 0) sum / count else 128.0
        }

        /**
         * Lightweight Laplacian second-difference variance over a 32x32 sample grid.
         * Heavily blurred / out-of-focus pocket shots yield low values (< 25.0).
         */
        fun computeSharpnessVariance(bitmap: Bitmap): Double {
            val width = bitmap.width
            val height = bitmap.height
            if (width < 4 || height < 4) return DEFAULT_SHARPNESS_VARIANCE

            fun luma(px: Int): Double {
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                return 0.299 * r + 0.587 * g + 0.114 * b
            }

            val stepX = max(1, width / 32)
            val stepY = max(1, height / 32)
            var sum = 0.0
            var sumSq = 0.0
            var count = 0

            var y = 1
            while (y < height - 1) {
                var x = 1
                while (x < width - 1) {
                    val c = luma(bitmap.getPixel(x, y))
                    val lap = 4.0 * c -
                        luma(bitmap.getPixel(x - 1, y)) -
                        luma(bitmap.getPixel(x + 1, y)) -
                        luma(bitmap.getPixel(x, y - 1)) -
                        luma(bitmap.getPixel(x, y + 1))
                    sum += lap
                    sumSq += lap * lap
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count <= 1) return DEFAULT_SHARPNESS_VARIANCE
            val mean = sum / count
            return max(0.0, (sumSq / count) - (mean * mean))
        }

        fun loadDownsampledBitmap(
            context: Context,
            uri: Uri,
            maxDim: Int = MAX_BITMAP_DIMENSION,
        ): Bitmap? {
            return try {
                val resolver = context.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val rawW = boundsOpts.outWidth
                val rawH = boundsOpts.outHeight
                if (rawW <= 0 || rawH <= 0) return null

                var sampleSize = 1
                while (rawW / (sampleSize * 2) >= maxDim && rawH / (sampleSize * 2) >= maxDim) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return null

                val rotationDegrees = resolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (
                        exif.getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL,
                        )
                    ) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f

                val maxCurrent = max(decoded.width, decoded.height)
                val needsScale = maxCurrent > maxDim
                if (!needsScale && rotationDegrees == 0f) {
                    return decoded
                }

                val scale = if (needsScale) maxDim.toFloat() / maxCurrent.toFloat() else 1f
                val matrix = Matrix().apply {
                    if (scale != 1f) postScale(scale, scale)
                    if (rotationDegrees != 0f) postRotate(rotationDegrees)
                }
                val transformed = Bitmap.createBitmap(
                    decoded,
                    0,
                    0,
                    decoded.width,
                    decoded.height,
                    matrix,
                    true,
                )
                if (transformed !== decoded) {
                    decoded.recycle()
                }
                transformed
            } catch (_: Exception) {
                null
            }
        }

        private suspend fun <T> awaitTask(task: Task<T>): T =
            suspendCancellableCoroutine { cont ->
                task.addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }.addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(e)
                }.addOnCanceledListener {
                    cont.cancel()
                }
            }
    }
}
