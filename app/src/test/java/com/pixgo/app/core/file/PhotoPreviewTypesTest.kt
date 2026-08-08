package com.pixgo.app.core.file

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoPreviewTypesTest {

    @Test
    fun previewResultCarriesRemoteFileSize() {
        val result = PhotoPreviewResult(
            bitmap = null,
            fileName = "camera-photo.jpg",
            isRawPreview = false,
            fileSize = 11_600_000L
        )

        assertEquals(11_600_000L, result.fileSize)
    }

    @Test
    fun previewResultDefaultsUnknownFileSizeToZero() {
        val result = PhotoPreviewResult(
            bitmap = null,
            fileName = "camera-photo.jpg",
            isRawPreview = false
        )

        assertEquals(0L, result.fileSize)
    }
}
