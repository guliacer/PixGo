package com.pixgo.app.viewmodel

import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompanionJpegSelectionTest {

    @Test
    fun matchesPlaceholderJpegByNearbyMtpHandleInSameDirectory() {
        val raw = cameraFile(
            name = "DSC07001.ARW",
            path = "mtp/1574899/2026-06-21/DSC07001.ARW",
            type = FileType.RAW
        )
        val companion = cameraFile(
            name = "object_1574897.JPG",
            path = "mtp/1574897/2026-06-21/object_1574897.JPG",
            type = FileType.JPEG
        )

        assertEquals(companion, findCompanionJpegForRaw(raw, listOf(raw, companion)))
    }

    @Test
    fun prefersExactNameBeforeHeuristicMatch() {
        val raw = cameraFile(
            name = "DSC07001.ARW",
            path = "mtp/1574899/2026-06-21/DSC07001.ARW",
            type = FileType.RAW
        )
        val exact = cameraFile(
            name = "DSC07001.JPG",
            path = "mtp/1574700/2026-06-21/DSC07001.JPG",
            type = FileType.JPEG
        )
        val nearbyPlaceholder = cameraFile(
            name = "object_1574897.JPG",
            path = "mtp/1574897/2026-06-21/object_1574897.JPG",
            type = FileType.JPEG
        )

        assertEquals(exact, findCompanionJpegForRaw(raw, listOf(raw, nearbyPlaceholder, exact)))
    }

    @Test
    fun matchesFlatListedJpegToRecursiveRawPathByNearbyHandle() {
        val raw = cameraFile(
            name = "DSC06731.ARW",
            path = "mtp/1048955/2026-06-19/DSC06731.ARW",
            type = FileType.RAW
        )
        val companion = cameraFile(
            name = "object_1048953.JPG",
            path = "mtp/1048953/object_1048953.JPG",
            type = FileType.JPEG
        )

        assertEquals(companion, findCompanionJpegForRaw(raw, listOf(raw, companion)))
    }

    @Test
    fun doesNotPairUnrelatedFileFromAnotherDirectory() {
        val raw = cameraFile(
            name = "DSC07001.ARW",
            path = "mtp/1574899/2026-06-21/DSC07001.ARW",
            type = FileType.RAW
        )
        val unrelated = cameraFile(
            name = "object_1574000.JPG",
            path = "mtp/1574000/2026-06-20/object_1574000.JPG",
            type = FileType.JPEG
        )

        assertNull(findCompanionJpegForRaw(raw, listOf(raw, unrelated)))
    }

    private fun cameraFile(name: String, path: String, type: FileType) = CameraFile(
        name = name,
        path = path,
        size = 1L,
        type = type,
        modifiedTime = 0L
    )
}
