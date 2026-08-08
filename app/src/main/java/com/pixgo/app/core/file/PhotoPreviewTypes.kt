package com.pixgo.app.core.file

import android.graphics.Bitmap

data class PhotoMetadata(
    val captureTime: Long? = null,
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val lensModel: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val focalLength: String? = null,
    val iso: String? = null,
    val width: Int? = null,
    val height: Int? = null
)

data class PhotoPreviewResult(
    val bitmap: Bitmap?,
    val fileName: String,
    val isRawPreview: Boolean,
    val metadata: PhotoMetadata? = null,
    val fileSize: Long = 0L,
    val rotationDegrees: Float = 0f,
    val errorMessage: String? = null
)
