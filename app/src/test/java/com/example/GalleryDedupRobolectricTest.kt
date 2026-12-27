package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MediaItem
import com.example.data.repository.MediaStoreRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GalleryDedupRobolectricTest {

    @Test
    fun stableKey_distinguishesImageAndVideoWithSameId() {
        val photo = MediaItem(
            id = 42L,
            uri = Uri.parse("content://media/external/images/media/42"),
            displayName = "IMG_001.jpg",
            mimeType = "image/jpeg",
            dateAddedSec = 100L,
            sizeBytes = 1024L,
            isVideo = false
        )
        val video = MediaItem(
            id = 42L,
            uri = Uri.parse("content://media/external/video/media/42"),
            displayName = "VID_001.mp4",
            mimeType = "video/mp4",
            dateAddedSec = 100L,
            sizeBytes = 2048L,
            isVideo = true
        )
        assertNotEquals(photo.stableKey, video.stableKey)
        assertEquals("i_42", photo.stableKey)
        assertEquals("v_42", video.stableKey)
    }

    @Test
    fun deduplicateGalleryItems_removesEmptyAndDuplicatesAndSortsNewestFirst() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MediaStoreRepository(context)

        val uri1 = Uri.parse("content://media/external/images/media/1")
        val uri2 = Uri.parse("content://media/external/images/media/2")
        val uri3 = Uri.parse("content://media/external/video/media/1")
        val uriEmpty = Uri.parse("content://media/external/images/media/99")

        val input = listOf(
            MediaItem(1L, uri1, "LUMINA_01.jpg", "image/jpeg", 10L, 5000L, isVideo = false, dateModifiedSec = 10L),
            MediaItem(1L, uri1, "LUMINA_01.jpg", "image/jpeg", 10L, 5000L, isVideo = false, dateModifiedSec = 10L),
            MediaItem(2L, uri2, "lumina_01.jpg", "image/jpeg", 12L, 5000L, isVideo = false, dateModifiedSec = 12L),
            MediaItem(1L, uri3, "LUMINA_01.mp4", "video/mp4", 20L, 9000L, isVideo = true, dateModifiedSec = 25L),
            MediaItem(99L, uriEmpty, "EMPTY.jpg", "image/jpeg", 99L, 0L, isVideo = false)
        )

        val deduped = repo.deduplicateGalleryItems(input)
        assertEquals(2, deduped.size)
        assertEquals("v_1", deduped[0].stableKey)
        assertEquals("i_1", deduped[1].stableKey)
    }
}
