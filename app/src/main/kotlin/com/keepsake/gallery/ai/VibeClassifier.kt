package com.keepsake.gallery.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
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
)

data class VibeClassificationResult(
    val aiTags: List<String>,
    val vibeScore: Float,
    val isVerifiedGoodVibe: Boolean,
    val disqualificationReason: String? = null,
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

    private val imageLabeler: ImageLabeler by lazy {
        val options = ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.45f)
            .build()
        ImageLabeling.getClient(options)
    }

    suspend fun classifyUri(
        context: Context,
        uri: Uri,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult = withContext(Dispatchers.Default) {
        val bitmap = loadDownsampledBitmap(context, uri, MAX_BITMAP_DIMENSION)
            ?: return@withContext VibeClassificationResult(
                aiTags = emptyList(),
                vibeScore = 0f,
                isVerifiedGoodVibe = false,
                disqualificationReason = "Unable to decode bitmap",
            )

        try {
            classifyBitmap(bitmap, relativePathOrBucket, isSuppressed)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun classifyBitmap(
        bitmap: Bitmap,
        relativePathOrBucket: String,
        isSuppressed: Boolean,
    ): VibeClassificationResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces = awaitTask(faceDetector.process(image))
        val rawLabels = awaitTask(imageLabeler.process(image))

        val maxSmile = faces.mapNotNull { it.smilingProbability }
            .filter { it >= 0f }
            .maxOrNull() ?: -1f

        val detectedLabels = rawLabels.map { DetectedLabel(it.text, it.confidence) }
        val avgLuminance = computeAverageLuminance(bitmap)

        return evaluateSignals(
            VibeSignals(
                faceCount = faces.size,
                maxSmilingProbability = maxSmile,
                labels = detectedLabels,
                relativePathOrBucket = relativePathOrBucket,
                averageLuminance = avgLuminance,
                isSuppressed = isSuppressed,
            )
        )
    }

    override fun close() {
        runCatching { faceDetector.close() }
        runCatching { imageLabeler.close() }
    }

    companion object {
        const val MAX_BITMAP_DIMENSION = 512
        const val MIN_LABEL_CONFIDENCE = 0.65f
        const val MIN_SMILE_PROBABILITY = 0.70f
        const val VERIFIED_VIBE_THRESHOLD = 0.65f
        const val MIN_LUMINANCE = 18.0
        const val MAX_LUMINANCE = 245.0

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
            "food",
            "vacation",
            "pet",
            "dog",
            "cat",
            "fun",
            "party",
            "holiday",
            "festival",
            "cake",
            "travel",
            "picnic",
            "smile",
            "concert",
            "flower",
            "garden",
        )

        /**
         * Pure Stage 1 + Stage 2 cross-verification evaluation.
         */
        fun evaluateSignals(signals: VibeSignals): VibeClassificationResult {
            val tags = LinkedHashSet<String>()
            var vibeScore = 0f

            // Stage 1A: Face Detection signals
            if (signals.faceCount == 1) {
                tags.add("Solo")
                tags.add("People")
            } else if (signals.faceCount >= 2) {
                tags.add("Friends")
                tags.add("People")
            }

            if (signals.maxSmilingProbability >= MIN_SMILE_PROBABILITY) {
                val smileBoost = (0.72f + (signals.maxSmilingProbability - MIN_SMILE_PROBABILITY) * 0.85f)
                    .coerceIn(0.72f, 0.98f)
                vibeScore = max(vibeScore, smileBoost)
                tags.add("Happy")
            } else if (signals.maxSmilingProbability >= 0.40f) {
                vibeScore = max(vibeScore, signals.maxSmilingProbability * 0.75f)
            }

            // Stage 1B: Image Labeling signals (confidence >= 0.65f for category mapping)
            val confidentLabels = signals.labels.filter { it.confidence >= MIN_LABEL_CONFIDENCE }
            for (label in confidentLabels) {
                val lower = label.text.lowercase(Locale.US)
                if (PEOPLE_KEYWORDS.any { lower.contains(it) }) {
                    tags.add("People")
                    vibeScore = max(vibeScore, min(0.64f, label.confidence * 0.72f))
                }
                if (ANIMAL_KEYWORDS.any { lower.contains(it) }) {
                    tags.add("Animals")
                    vibeScore = max(vibeScore, min(0.70f, label.confidence * 0.78f))
                }
                if (LANDSCAPE_KEYWORDS.any { lower.contains(it) }) {
                    tags.add("Landscape")
                    vibeScore = max(vibeScore, min(0.62f, label.confidence * 0.7f))
                }
                if (ABSTRACT_KEYWORDS.any { lower.contains(it) }) {
                    tags.add("Abstract")
                    vibeScore = max(vibeScore, min(0.50f, label.confidence * 0.6f))
                }
                if (HAPPY_BOOST_KEYWORDS.any { lower.contains(it) }) {
                    val sceneBoost = (0.65f + (label.confidence - MIN_LABEL_CONFIDENCE) * 0.80f)
                        .coerceIn(0.65f, 0.95f)
                    vibeScore = max(vibeScore, sceneBoost)
                    tags.add("Happy")
                }
            }

            // Stage 2: Cross-Verification Gate (Disqualify non-memories & poor exposure)
            val pathLower = signals.relativePathOrBucket.lowercase(Locale.US)
            val disqualifiedFolder = DISQUALIFIED_FOLDER_KEYWORDS.firstOrNull { pathLower.contains(it) }
            val disqualifiedLabel = signals.labels
                .filter { it.confidence >= 0.45f }
                .firstOrNull { lbl ->
                    val lower = lbl.text.lowercase(Locale.US)
                    DISQUALIFIED_LABEL_KEYWORDS.any { lower.contains(it) }
                }

            val badLuminanceReason = when {
                signals.averageLuminance < MIN_LUMINANCE -> "Pitch dark frame (luminance=${signals.averageLuminance.toInt()})"
                signals.averageLuminance > MAX_LUMINANCE -> "Overexposed frame (luminance=${signals.averageLuminance.toInt()})"
                else -> null
            }

            val disqualificationReason = when {
                signals.isSuppressed -> "Suppressed by user"
                disqualifiedFolder != null -> "Non-memory folder ($disqualifiedFolder)"
                disqualifiedLabel != null -> "Non-memory content (${disqualifiedLabel.text})"
                badLuminanceReason != null -> badLuminanceReason
                else -> null
            }

            val isDisqualified = disqualificationReason != null
            if (isDisqualified) {
                tags.remove("Happy")
            }

            val verified = !isDisqualified && vibeScore >= VERIFIED_VIBE_THRESHOLD

            return VibeClassificationResult(
                aiTags = tags.toList(),
                vibeScore = if (isDisqualified) min(vibeScore, 0.25f) else vibeScore,
                isVerifiedGoodVibe = verified,
                disqualificationReason = disqualificationReason,
            )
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
