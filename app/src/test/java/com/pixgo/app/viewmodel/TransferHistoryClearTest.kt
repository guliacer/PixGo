package com.pixgo.app.viewmodel

import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferHistoryClearTest {

    @Test
    fun historyOnlyPreviewKeepsHistorySourceOfTruth() {
        val history = listOf(
            cameraFile("a.jpg", modified = 20L),
            cameraFile("b.jpg", modified = 10L)
        )
        val result = historyOnlyPreviewFiles(history)
        assertEquals(listOf("a.jpg", "b.jpg"), result.map { it.name })
    }

    @Test
    fun emptyHistoryMeansEmptyPreviewEvenIfDiskWouldHaveFiles() {
        // 清空记录后刷新不得依赖磁盘扫描结果“复活”条目。
        val result = historyOnlyPreviewFiles(emptyList())
        assertTrue(result.isEmpty())
    }

    @Test
    fun historyOnlyPreviewDedupesByPathCase() {
        val history = listOf(
            cameraFile("DSC0001.JPG", path = "/sdcard/Pictures/Photo/DSC0001.JPG", modified = 2L),
            cameraFile("DSC0001.JPG", path = "/sdcard/Pictures/Photo/dsc0001.jpg", modified = 1L)
        )
        val result = historyOnlyPreviewFiles(history)
        assertEquals(1, result.size)
    }

    @Test
    fun mediaStoreNormalizedSiblingDetectsPhotoToPicturesPhoto() {
        assertTrue(
            isMediaStoreNormalizedSibling(
                "/storage/emulated/0/Photo",
                "/storage/emulated/0/Pictures/Photo"
            )
        )
        assertTrue(
            isMediaStoreNormalizedSibling(
                "/storage/emulated/0/Pictures/Photo",
                "/storage/emulated/0/Photo"
            )
        )
    }

    @Test
    fun mediaStoreNormalizedSiblingRejectsUnrelatedFolders() {
        assertFalse(
            isMediaStoreNormalizedSibling(
                "/storage/emulated/0/Photo",
                "/storage/emulated/0/DCIM/Camera"
            )
        )
    }

    @Test
    fun buildHistorySearchDirectoriesAddsPicturesVariantForPhotoRoot() {
        val dirs = buildHistorySearchDirectories(
            java.io.File("/storage/emulated/0/Photo"),
            externalStorageRoot = "/storage/emulated/0"
        ).map { it.absolutePath.replace('\\', '/') }
        assertTrue(dirs.any { it.endsWith("/Photo") })
        assertTrue(dirs.any { it.endsWith("/Pictures/Photo") })
    }

    @Test
    fun volumeRelativePathStripsStoragePrefix() {
        assertEquals("Photo", volumeRelativePath("/storage/emulated/0/Photo"))
        assertEquals("Pictures/Photo", volumeRelativePath("/storage/emulated/0/Pictures/Photo"))
    }

    private fun cameraFile(
        name: String,
        path: String = "/tmp/$name",
        modified: Long = 0L
    ): CameraFile {
        return CameraFile(
            name = name,
            path = path,
            size = 1L,
            type = FileType.JPEG,
            modifiedTime = modified
        )
    }
}
