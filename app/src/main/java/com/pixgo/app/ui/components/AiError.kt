package com.pixgo.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.pixgo.app.ui.localization.pixGoStringResource as stringResource
import com.pixgo.app.R
import com.pixgo.app.ui.test.PixGoTestTags

@Composable
fun AiError(code: String) {
    val resource = when (code) {
        "PROVIDER_ERROR", "OPERATION_FAILED" -> R.string.ai_connection_failed
        "MODELS_EMPTY" -> R.string.ai_error_models_empty
        "PHOTO_IMPORT_FAILED" -> R.string.ai_photo_import_failed
        "PHOTO_IMPORT_SIZE" -> R.string.ai_photo_import_size
        "PHOTO_IMPORT_FORMAT" -> R.string.ai_photo_import_format
        "PHOTO_ALREADY_SELECTED" -> R.string.ai_photo_already_selected
        "INVALID_CONFIG", "INVALID_URL", "KEY_REQUIRED", "KEYSTORE" -> R.string.ai_error_config
        "SERVICE_REQUIRED", "MODEL_REQUIRED", "CAPABILITY_REQUIRED" -> R.string.ai_error_model
        "VISION_UNVERIFIED" -> R.string.ai_error_vision
        "EDIT_UNVERIFIED", "MULTI_UNVERIFIED" -> R.string.ai_error_edit
        "AUTH" -> R.string.ai_error_auth
        "PROTOCOL" -> R.string.ai_error_protocol
        "NETWORK", "RATE_LIMIT" -> R.string.ai_error_network
        "IMAGE_SIZE", "IMAGE_FORMAT", "ASSET_MISSING", "REFERENCE_LIMIT" -> R.string.ai_error_input
        "INPUT_CHANGED", "CONFIG_CHANGED" -> R.string.ai_error_changed
        "INTERRUPTED" -> R.string.ai_error_interrupted
        "INVALID_ANALYSIS" -> R.string.ai_error_analysis
        else -> R.string.ai_error
    }
    Text(stringResource(resource, code), color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(PixGoTestTags.AI_ERROR))
}
