package com.keepsake.gallery

import com.keepsake.gallery.ai.DetectedLabel
import com.keepsake.gallery.ai.VibeClassifier
import com.keepsake.gallery.ai.VibeSignals
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.local.PhotoMetaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VibeClassifierTest {

    @Test
    fun smilingSoloPhoto_passesCrossVerificationAsVerifiedGoodVibe() {
        val result = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.88f,
                labels = listOf(DetectedLabel("Smile", 0.78f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 132.0,
                isSuppressed = false,
            )
        )

        assertTrue(result.isVerifiedGoodVibe)
        assertTrue(result.vibeScore >= VibeClassifier.VERIFIED_VIBE_THRESHOLD)
        assertTrue("Solo" in result.aiTags)
        assertTrue("Happy" in result.aiTags)
        assertNull(result.disqualificationReason)
    }

    @Test
    fun smilingFriendsInBeachScene_addsFriendsLandscapeHappy() {
        val result = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 3,
                maxSmilingProbability = 0.91f,
                labels = listOf(
                    DetectedLabel("Beach", 0.85f),
                    DetectedLabel("Sunset", 0.74f),
                ),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 148.0,
            )
        )

        assertTrue(result.isVerifiedGoodVibe)
        assertTrue("Friends" in result.aiTags)
        assertTrue("Landscape" in result.aiTags)
        assertTrue("Happy" in result.aiTags)
    }

    @Test
    fun screenshotFolderOrReceiptLabel_isDisqualifiedEvenWithSmile() {
        val screenshotByFolder = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.95f,
                labels = emptyList(),
                relativePathOrBucket = "Pictures/Screenshots/",
                averageLuminance = 160.0,
            )
        )
        assertFalse(screenshotByFolder.isVerifiedGoodVibe)
        assertNotNull(screenshotByFolder.disqualificationReason)

        val receiptByLabel = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.92f,
                labels = listOf(
                    DetectedLabel("Receipt", 0.79f),
                    DetectedLabel("Document", 0.70f),
                ),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 180.0,
            )
        )
        assertFalse(receiptByLabel.isVerifiedGoodVibe)
        assertNotNull(receiptByLabel.disqualificationReason)

        val whatsappDocs = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 2,
                maxSmilingProbability = 0.85f,
                labels = listOf(DetectedLabel("Vacation", 0.82f)),
                relativePathOrBucket = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Documents/",
                averageLuminance = 140.0,
            )
        )
        assertFalse(whatsappDocs.isVerifiedGoodVibe)
        assertEquals("Non-memory folder (whatsapp documents)", whatsappDocs.disqualificationReason)
    }

    @Test
    fun suppressedOrExtremeLuminancePhoto_cannotBeVerifiedGoodVibe() {
        val suppressed = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 2,
                maxSmilingProbability = 0.94f,
                labels = listOf(DetectedLabel("Celebration", 0.90f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 135.0,
                isSuppressed = true,
            )
        )
        assertFalse(suppressed.isVerifiedGoodVibe)

        val pitchDark = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.90f,
                labels = emptyList(),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 9.0,
            )
        )
        assertFalse(pitchDark.isVerifiedGoodVibe)

        val blownOut = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.90f,
                labels = emptyList(),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 251.0,
            )
        )
        assertFalse(blownOut.isVerifiedGoodVibe)
    }

    @Test
    fun peopleAnimalsAndClutterLabels_classifyAndFilterProperly() {
        val dog = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 0,
                maxSmilingProbability = -1f,
                labels = listOf(DetectedLabel("Dog", 0.85f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 130.0,
            )
        )
        assertTrue("Animals" in dog.aiTags)
        assertTrue(dog.isVerifiedGoodVibe)

        val plantClutter = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 0,
                maxSmilingProbability = -1f,
                labels = listOf(DetectedLabel("Houseplant", 0.82f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 140.0,
            )
        )
        assertFalse(plantClutter.isVerifiedGoodVibe)
        assertNotNull(plantClutter.disqualificationReason)
    }

    @Test
    fun posterWithFaceAndText_andPassportPhoto_areDisqualifiedFromMemoriesOnly() {
        // Real candid face photo passes and appears in Memories Only
        val candid = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.85f,
                labels = listOf(DetectedLabel("Outdoor", 0.78f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 135.0,
                recognizedTextChars = 0,
                recognizedTextBlocks = 0,
                textAreaRatio = 0f,
                isPassportPhoto = false,
            )
        )
        assertTrue(candid.isVerifiedGoodVibe)
        assertFalse(candid.isClutter)
        assertTrue("People" in candid.aiTags)
        assertTrue(
            KeepsakeRepository.isMemoryFrontPageEligible(
                PhotoMetaEntity(
                    mediaStoreId = 1L,
                    aiTags = candid.aiTags.joinToString(","),
                    vibeScore = candid.vibeScore,
                    isVerifiedGoodVibe = candid.isVerifiedGoodVibe,
                    updatedAt = 1000L,
                )
            )
        )

        // Poster with a face + >= 25 chars of text is disqualified & excluded from Memories Only
        val posterWithFace = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.88f,
                labels = listOf(DetectedLabel("Person", 0.90f)),
                relativePathOrBucket = "Pictures/Downloads/",
                averageLuminance = 150.0,
                recognizedTextChars = 32,
                recognizedTextBlocks = 2,
                textAreaRatio = 0.06f,
                isPassportPhoto = false,
            )
        )
        assertTrue(posterWithFace.isClutter)
        assertFalse(posterWithFace.isVerifiedGoodVibe)
        assertFalse("People" in posterWithFace.aiTags)
        assertFalse(
            KeepsakeRepository.isMemoryFrontPageEligible(
                PhotoMetaEntity(
                    mediaStoreId = 2L,
                    aiTags = posterWithFace.aiTags.joinToString(","),
                    vibeScore = posterWithFace.vibeScore,
                    isVerifiedGoodVibe = posterWithFace.isVerifiedGoodVibe,
                    updatedAt = 1000L,
                )
            )
        )

        // Centered, straight-on single face on solid uniform studio background (passport photo) is disqualified
        assertTrue(
            VibeClassifier.isLikelyPassportGeometry(
                faceCount = 1,
                centerXRatio = 0.50f,
                headEulerAngleY = 2.0f,
                headEulerAngleZ = -1.5f,
                faceWidthRatio = 0.34f,
                faceAreaRatio = 0.16f,
            )
        )
        val passport = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.15f,
                labels = listOf(DetectedLabel("Person", 0.92f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 175.0,
                isPassportPhoto = true,
            )
        )
        assertTrue(passport.isClutter)
        assertFalse(passport.isVerifiedGoodVibe)
        assertFalse("People" in passport.aiTags)
        assertFalse(
            KeepsakeRepository.isMemoryFrontPageEligible(
                PhotoMetaEntity(
                    mediaStoreId = 3L,
                    aiTags = passport.aiTags.joinToString(","),
                    vibeScore = passport.vibeScore,
                    isVerifiedGoodVibe = passport.isVerifiedGoodVibe,
                    updatedAt = 1000L,
                )
            )
        )
    }

    @Test
    fun monitorAndScreenLabels_areDisqualifiedEvenWithFace() {
        val monitorPhoto = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.85f,
                labels = listOf(
                    DetectedLabel("Monitor", 0.68f),
                    DetectedLabel("Screen", 0.62f),
                ),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 135.0,
                hasCameraExif = true,
            )
        )
        assertTrue(monitorPhoto.isClutter)
        assertFalse(monitorPhoto.isVerifiedGoodVibe)
        assertFalse("People" in monitorPhoto.aiTags)
        assertNotNull(monitorPhoto.disqualificationReason)
    }

    @Test
    fun noExifWeddingInvitationWithFaceAndEightChars_isDisqualified() {
        val weddingInvite = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 2,
                maxSmilingProbability = 0.90f,
                labels = listOf(DetectedLabel("Person", 0.91f)),
                relativePathOrBucket = "WhatsApp/Media/WhatsApp Images/",
                averageLuminance = 190.0,
                recognizedTextChars = 8,
                recognizedTextBlocks = 1,
                textAreaRatio = 0.02f,
                hasCameraExif = false,
            )
        )
        assertTrue(weddingInvite.isClutter)
        assertFalse(weddingInvite.isVerifiedGoodVibe)
        assertFalse("People" in weddingInvite.aiTags)
        assertNotNull(weddingInvite.disqualificationReason)
    }

    @Test
    fun realCameraPhotoWithExifAndMinorText_passesAsMemory() {
        val realPhoto = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.89f,
                labels = listOf(DetectedLabel("Person", 0.93f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 142.0,
                recognizedTextChars = 8,
                recognizedTextBlocks = 1,
                textAreaRatio = 0.01f,
                hasCameraExif = true,
            )
        )
        assertFalse(realPhoto.isClutter)
        assertTrue(realPhoto.isVerifiedGoodVibe)
        assertTrue("People" in realPhoto.aiTags)
        assertNull(realPhoto.disqualificationReason)
    }

    @Test
    fun fruitFoodAndNonAllowlistObjects_areRejectedFromMemoriesOnly() {
        val fruitPhoto = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 0,
                maxSmilingProbability = -1f,
                labels = listOf(
                    DetectedLabel("Fruit", 0.91f),
                    DetectedLabel("Food", 0.87f),
                ),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 155.0,
                hasCameraExif = true,
            )
        )
        assertTrue(fruitPhoto.isClutter)
        assertFalse(fruitPhoto.isVerifiedGoodVibe)
        assertFalse(
            KeepsakeRepository.isMemoryFrontPageEligible(
                PhotoMetaEntity(
                    mediaStoreId = 10L,
                    aiTags = fruitPhoto.aiTags.joinToString(","),
                    vibeScore = fruitPhoto.vibeScore,
                    isVerifiedGoodVibe = fruitPhoto.isVerifiedGoodVibe,
                    updatedAt = 1000L,
                )
            )
        )

        val unlabelledObject = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 0,
                maxSmilingProbability = -1f,
                labels = listOf(DetectedLabel("Tableware", 0.84f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 140.0,
                hasCameraExif = true,
            )
        )
        assertTrue(unlabelledObject.isClutter)
        assertFalse(unlabelledObject.isVerifiedGoodVibe)
    }

    @Test
    fun rejectedCameraPhotoWithAccuratePass2Face_isRescuedToFrontPage() {
        // Pass 1 (384px fast) missed a small/angled face
        val pass1Rejected = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 0,
                maxSmilingProbability = -1f,
                labels = listOf(DetectedLabel("Room", 0.72f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 110.0,
                hasCameraExif = true,
            )
        )
        assertFalse(pass1Rejected.isVerifiedGoodVibe)

        // Pass 2 (640px ACCURATE) detects the real face -> rescued & marked VERIFICATION_PASS
        val pass2Rescued = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.55f,
                labels = listOf(DetectedLabel("Person", 0.85f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 110.0,
                hasCameraExif = true,
            )
        )
        assertFalse(pass2Rescued.isClutter)
        assertTrue(pass2Rescued.isVerifiedGoodVibe)
        assertTrue("People" in pass2Rescued.aiTags)
        assertTrue(
            KeepsakeRepository.isMemoryFrontPageEligible(
                PhotoMetaEntity(
                    mediaStoreId = 11L,
                    aiTags = pass2Rescued.aiTags.joinToString(","),
                    vibeScore = pass2Rescued.vibeScore,
                    isVerifiedGoodVibe = pass2Rescued.isVerifiedGoodVibe,
                    verificationState = PhotoMetaEntity.VERIFICATION_PASS,
                    updatedAt = 2000L,
                )
            )
        )
    }

    @Test
    fun blurryPocketShot_receivesLowerVibeScoreThanSharpCandid() {
        val sharp = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.86f,
                labels = listOf(DetectedLabel("Person", 0.90f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 135.0,
                hasCameraExif = true,
                sharpnessVariance = 180.0,
            )
        )
        val blurry = VibeClassifier.evaluateSignals(
            VibeSignals(
                faceCount = 1,
                maxSmilingProbability = 0.86f,
                labels = listOf(DetectedLabel("Person", 0.90f)),
                relativePathOrBucket = "DCIM/Camera/",
                averageLuminance = 135.0,
                hasCameraExif = true,
                sharpnessVariance = 6.0,
            )
        )

        assertTrue(sharp.isVerifiedGoodVibe)
        assertTrue(blurry.vibeScore < sharp.vibeScore)
        assertFalse(blurry.isVerifiedGoodVibe)
    }
}
