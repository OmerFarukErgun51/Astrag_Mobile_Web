package com.astrag.mobile.web

import com.astrag.mobile.web.domain.canPublishQueuedPhoto
import com.astrag.mobile.web.domain.messageDraftAfterSend
import com.astrag.mobile.web.domain.photoDecodeSampleSize
import com.astrag.mobile.web.domain.queuedPhotoAccountMatches
import kotlin.test.*

class UploadAndMessageRaceTest {
    @Test fun aQueuedPhotoWaitsWhileItsAccountIsSignedOutOrAnotherAccountIsOpen() {
        assertTrue(queuedPhotoAccountMatches("account-a", "account-a"))
        assertFalse(queuedPhotoAccountMatches("account-a", null))
        assertFalse(queuedPhotoAccountMatches("account-a", "account-b"))
        assertTrue(queuedPhotoAccountMatches(null, "legacy-account"))
        assertFalse(queuedPhotoAccountMatches(null, null))
    }

    @Test fun panoramicAndPortraitPhotosAreDecodedWithinBothDimensionLimits() {
        for ((width, height) in listOf(48000 to 1000, 1000 to 48000, 8000 to 6000, 1201 to 400, Int.MAX_VALUE to 20)) {
            val sample = photoDecodeSampleSize(width, height)
            assertTrue((width.toLong() + sample - 1) / sample <= 1200)
            assertTrue((height.toLong() + sample - 1) / sample <= 1200)
        }
        assertEquals(1, photoDecodeSampleSize(640, 480))
        assertEquals(1, photoDecodeSampleSize(-1, -1))
    }

    @Test fun deletedReplacedAndPaidRecordsRejectAnEarlierUpload() {
        val original = "/private/photo-old.jpg"
        assertTrue(canPublishQueuedPhoto(original, original))
        assertFalse(canPublishQueuedPhoto(null, original))
        assertFalse(canPublishQueuedPhoto("", original))
        assertFalse(canPublishQueuedPhoto("/private/photo-new.jpg", original))
        assertFalse(canPublishQueuedPhoto("https://storage/new.jpg", original))
        assertFalse(canPublishQueuedPhoto(original, original, closed = true))
        assertFalse(canPublishQueuedPhoto("", ""))
    }

    @Test fun oldAcknowledgementDoesNotEraseTheNextMessageOrAFailedDraft() {
        assertEquals("", messageDraftAfterSend(" İlk mesaj ", " İlk mesaj ", true))
        assertEquals("İkinci mesaj", messageDraftAfterSend("İkinci mesaj", "İlk mesaj", true))
        assertEquals("İlk mesaj", messageDraftAfterSend("İlk mesaj", "İlk mesaj", false))
        assertEquals("Düzeltilmiş mesaj", messageDraftAfterSend("Düzeltilmiş mesaj", "İlk mesaj", false))
    }
}
