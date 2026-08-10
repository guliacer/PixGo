package com.pixgo.app.core.file

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSavePathTest {

    @Test
    fun defaultRelativePathMapsToPublicPictures() {
        assertEquals(
            "Pictures/Photo",
            FileSaveHelper.normalizePublicRelativeSavePath("Photo")
        )
        assertEquals(
            "Pictures/Photo",
            FileSaveHelper.normalizePublicRelativeSavePath("")
        )
        assertEquals(
            "Pictures/Photo",
            FileSaveHelper.normalizePublicRelativeSavePath("  /Photo/  ")
        )
    }

    @Test
    fun alreadyPublicRootsArePreserved() {
        assertEquals(
            "Pictures/Camera",
            FileSaveHelper.normalizePublicRelativeSavePath("Pictures/Camera")
        )
        assertEquals(
            "DCIM/PixGo",
            FileSaveHelper.normalizePublicRelativeSavePath("DCIM/PixGo")
        )
        assertEquals(
            "Movies/Clips",
            FileSaveHelper.normalizePublicRelativeSavePath("Movies/Clips")
        )
        assertEquals(
            "Download/Imports",
            FileSaveHelper.normalizePublicRelativeSavePath("Download/Imports")
        )
    }

    @Test
    fun nestedRelativePathIsPlacedUnderPictures() {
        assertEquals(
            "Pictures/Photo/Travel",
            FileSaveHelper.normalizePublicRelativeSavePath("Photo/Travel")
        )
    }

    @Test
    fun photoRootDivergesFromMediaStoreNormalizedPicturesPhoto() {
        // 用户配置/SAF 可能是 Photo，MediaStore 图像写入会归一化到 Pictures/Photo。
        // 历史记录必须写真实落盘路径，否则存在性检查会过滤掉已完成条目。
        val configured = FileSaveHelper.normalizePublicRelativeSavePath("Photo")
        assertEquals("Pictures/Photo", configured)
        assertEquals(
            "Pictures/Photo",
            FileSaveHelper.normalizePublicRelativeSavePath("Pictures/Photo")
        )
    }
}
