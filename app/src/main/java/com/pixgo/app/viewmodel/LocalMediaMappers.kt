package com.pixgo.app.viewmodel

import com.pixgo.app.core.file.CameraFile
import com.pixgo.app.core.file.FileManager
import com.pixgo.app.core.file.FileType
import java.io.File

internal val PreviewableImageFileTypes = setOf(
    FileType.JPEG,
    FileType.RAW
)

internal val PreviewableLocalMediaFileTypes = PreviewableImageFileTypes + FileType.VIDEO

internal fun File.toCameraFile(): CameraFile {
    return CameraFile(
        name = name,
        path = absolutePath,
        size = length(),
        type = FileManager.determineFileType(name),
        modifiedTime = lastModified(),
        thumbnailUri = absolutePath
    )
}

internal fun CameraFile.isPreviewableLocalMedia(): Boolean {
    return type in PreviewableLocalMediaFileTypes
}

internal fun List<File>.toPreviewableCameraFiles(): List<CameraFile> {
    return asSequence()
        .filter(File::exists)
        .map(File::toCameraFile)
        .filter(CameraFile::isPreviewableLocalMedia)
        .sortedByDescending { it.modifiedTime }
        .toList()
}

internal fun File.scanPreviewableCameraFiles(maxDepth: Int = 4): List<CameraFile> {
    return walkTopDown()
        .maxDepth(maxDepth)
        .filter(File::isFile)
        .map(File::toCameraFile)
        .filter(CameraFile::isPreviewableLocalMedia)
        .sortedByDescending { it.modifiedTime }
        .toList()
}
