package com.pixgo.app.ui.localization

import java.util.Locale

enum class AppStringKey {
    COMMON_BACK,
    COMMON_CANCEL,
    COMMON_CLEAR,
    COMMON_COPY,
    COMMON_DETAILS,
    COMMON_DONE,
    COMMON_LESS,
    COMMON_REFRESH,
    COMMON_RESET,
    COMMON_RETRY,
    COMMON_SAVE,
    COMMON_SELECTED,
    COMMON_START,
    COMMON_STOP,
    COMMON_CUSTOM,
    COMMON_UNKNOWN,
    COMMON_UNKNOWN_ERROR,
    FTP_AVERAGE_SPEED,
    FTP_BYTES,
    FTP_CLEAR_RECORDS_BODY,
    FTP_CLEAR_RECORDS_TITLE,
    FTP_CONFIG_HINT,
    FTP_CONFIG_PREVIEW_SAVE,
    FTP_CONFIG_PREVIEW_SERVER,
    FTP_CONFIG_PREVIEW_USER,
    FTP_CONFIG_PREVIEW_PASSWORD,
    FTP_CREDENTIALS_COPIED,
    FTP_DATA_PORTS,
    FTP_FILE,
    FTP_FILES,
    FTP_MODE,
    FTP_NETWORK,
    FTP_NO_RECEIVED_IMAGES,
    FTP_PASSWORD,
    FTP_PASSWORD_STRENGTH_STRONG,
    FTP_PASSWORD_STRENGTH_VALID,
    FTP_PASSWORD_STRENGTH_WEAK,
    FTP_PEAK_SPEED,
    FTP_PROGRESS,
    FTP_RECEIVE_TITLE,
    FTP_RECEIVED,
    FTP_RECEIVING,
    FTP_RESET_BODY_NEXT_START,
    FTP_RESET_BODY_RESTART_REQUIRED,
    FTP_RESET_TITLE,
    FTP_SAVE_FOLDER,
    FTP_SAVE_PATH,
    FTP_SERVER,
    FTP_START,
    FTP_STATUS,
    FTP_STOP,
    FTP_TRANSFER_DONE,
    FTP_UNABLE_NETWORK_ADDRESS,
    FTP_UNTITLED_FILE,
    FTP_USER,
    FTP_PORT,
    FTP_CONCURRENCY,
    FTP_STABILITY,
    FTP_SPEED,
    FTP_WAITING_FOR_DATA,
    FTP_LOW_THROUGHPUT,
    FTP_UNSTABLE_THROUGHPUT,
    FTP_STALLED,
    FTP_NORMAL,
    BACKUP_DB_NOT_OPEN,
    BACKUP_DB_FILE_NOT_FOUND,
    BACKUP_DB_FILE_TOO_LARGE,
    BACKUP_ENCRYPTION_FAILED,
    BACKUP_FAILED_RETRY,
    BACKUP_FILE_INVALID,
    BACKUP_FILE_TOO_LARGE,
    BACKUP_FILE_READ_ERROR,
    BACKUP_DECRYPTION_FAILED,
    BACKUP_RESTORED_DB_INVALID,
    BACKUP_RESTORE_FAILED_ROLLBACK,
    BACKUP_IMPORT_FAILED,
    BACKUP_FILE_FORMAT_INVALID,
    BACKUP_VALIDATION_FAILED,
    TROUBLESHOOT_SUMMARY_GENERATED,
    TROUBLESHOOT_RECOMMENDED_MODE_TITLE,
    TROUBLESHOOT_RECOMMENDED_MODE_DESC,
    TROUBLESHOOT_BRAND_TROUBLESHOOT_TITLE,
    TROUBLESHOOT_SWITCH_TRANSFER_MODE_TITLE,
    TROUBLESHOOT_SWITCH_TRANSFER_MODE_DESC,
    TROUBLESHOOT_USB_ALLOW_ACCESS_TITLE,
    TROUBLESHOOT_USB_ACCESS_GRANTED_DESC,
    TROUBLESHOOT_USB_ACCESS_NOT_GRANTED_DESC,
    TROUBLESHOOT_USB_ACCESS_GRANTED_ACTION,
    TROUBLESHOOT_USB_ACCESS_WAIT_ACTION,
    TROUBLESHOOT_USB_SWITCH_MODE_TITLE,
    TROUBLESHOOT_USB_SWITCH_MODE_DESC,
    TROUBLESHOOT_USB_SWITCH_MODE_ACTION,
    TROUBLESHOOT_USB_CHECK_ENDPOINTS_TITLE,
    TROUBLESHOOT_USB_CHECK_CABLE_TITLE,
    TROUBLESHOOT_USB_CHECK_CABLE_DESC,
    TROUBLESHOOT_FTP_KEEP_RECEIVE_TITLE,
    TROUBLESHOOT_FTP_KEEP_RECEIVE_DESC,
    TROUBLESHOOT_FTP_KEEP_RECEIVE_ACTION,
    TROUBLESHOOT_FTP_CHECK_NETWORK_TITLE,
    TROUBLESHOOT_FTP_CHECK_NETWORK_DESC,
    TROUBLESHOOT_OTHER_BRAND_DETECTED,
    TROUBLESHOOT_OTHER_BRAND_NO_USB_CAMERA,
    TROUBLESHOOT_OTHER_BRAND_USB_DETECTED,
    TROUBLESHOOT_OTHER_BRAND_GENERIC,
    TROUBLESHOOT_ISSUE_PERMISSION_PENDING,
    TROUBLESHOOT_ISSUE_FIRMWARE_COMPAT,
    TROUBLESHOOT_ISSUE_USB_NOT_READY,
    TROUBLESHOOT_ISSUE_NETWORK_PROBLEM,
    TROUBLESHOOT_ISSUE_BATTERY_BACKGROUND,
    TROUBLESHOOT_ISSUE_USB_NEEDS_DIAGNOSIS,
    TROUBLESHOOT_ISSUE_FTP_NEEDS_VERIFICATION,
    TROUBLESHOOT_USB_ISSUE_PERMISSION_NOT_GRANTED,
    TROUBLESHOOT_USB_ISSUE_NO_PTP_INTERFACE,
    TROUBLESHOOT_USB_ISSUE_BULK_INCOMPLETE,
    TROUBLESHOOT_DETAIL_USB_PERMISSION_GRANTED,
    TROUBLESHOOT_DETAIL_USB_PERMISSION_MISSING,
    TROUBLESHOOT_DETAIL_VENDOR_PRODUCT,
    TROUBLESHOOT_DETAIL_BULK_ENDPOINTS,
    TROUBLESHOOT_DETAIL_INTERFACE_CLASSES,
    TROUBLESHOOT_DETAIL_PTP_DETECTED,
    TROUBLESHOOT_DETAIL_PTP_NOT_DETECTED,
    TROUBLESHOOT_STATE_USB_PERMISSION_MISSING,
    TROUBLESHOOT_STATE_NO_PTP_CLASS,
    TROUBLESHOOT_STATE_BULK_INCOMPLETE,
    TROUBLESHOOT_STATE_USB_READY,
    TROUBLESHOOT_STEP_DESC_ALLOW_USB_PERMISSION,
    TROUBLESHOOT_STEP_DESC_NO_PTP_INTERFACE,
    TROUBLESHOOT_STEP_DESC_BULK_INCOMPLETE,
    TROUBLESHOOT_STEP_DESC_USB_LOOKS_OK,
    TROUBLESHOOT_STEP_DESC_CURRENT_STATE,
    TROUBLESHOOT_ACTION_GRANT_USB,
    TROUBLESHOOT_ACTION_SWITCH_USB_MODE,
    TROUBLESHOOT_ACTION_CHANGE_CABLE,
    TROUBLESHOOT_ACTION_USB_READY,
    TROUBLESHOOT_SONY_FTP_RECEIVER,
    TROUBLESHOOT_OTHER_CANON_NOT_MTP,
    TROUBLESHOOT_OTHER_PERMISSION_MISSING,
    TROUBLESHOOT_OTHER_CANON_SWITCH_MODE,
    TROUBLESHOOT_OTHER_REPLUG_GRANT_USB,
    TROUBLESHOOT_OTHER_NIKON_USB_MODE_WRONG,
    TROUBLESHOOT_OTHER_CONNECTION_UNSTABLE,
    TROUBLESHOOT_OTHER_NIKON_SWITCH_PTP,
    TROUBLESHOOT_OTHER_NOT_CHARGE_ONLY,
    TROUBLESHOOT_OTHER_FUJI_RAW_LIMITED,
    TROUBLESHOOT_OTHER_MODE_MISMATCH_TRANSFER,
    TROUBLESHOOT_OTHER_FUJI_USE_MTP,
    TROUBLESHOOT_OTHER_DISABLE_NETWORK_USB,
    TROUBLESHOOT_OTHER_PANA_MODE_MISMATCH_BROWSE,
    TROUBLESHOOT_OTHER_NETWORK_CONFLICT_USB,
    TROUBLESHOOT_OTHER_PANA_SELECT_MTP,
    TROUBLESHOOT_OTHER_DISABLE_REMOTE_RECONNECT,
    TROUBLESHOOT_OTHER_OLYMPUS_DETECT_UNSTABLE,
    TROUBLESHOOT_OTHER_NOT_TRANSFER_MODE,
    TROUBLESHOOT_OTHER_OLYMPUS_ENABLE_MTP,
    TROUBLESHOOT_OTHER_GRANT_USB_KEEP_MODE,
    TROUBLESHOOT_OTHER_TRY_MTP_PTP,
    TROUBLESHOOT_OTHER_RECONNECT_GRANT_DATA_CABLE,
    TRANSFER_CANCELLED,
    TRANSFER_CURRENT_FILE,
    TRANSFER_USB_READ_FAILED,
    TRANSFER_USB_STORAGE_READ_FAILED,
    TRANSFER_COPY_FAILED,
    TRANSFER_INSUFFICIENT_STORAGE,
    TRANSFER_INTEGRITY_CHECK_FAILED,
    TRANSFER_FAILED_WITH_MESSAGE,
    CONNECTION_FTP_WORKFLOW_ONLY,
    CONNECTION_FTP_RECEIVER_FALLBACK,
    CONNECTION_USB_FAILED,
    CONNECTION_USB_PERMISSION_DENIED,
    CONNECTION_NO_USB_DEVICE,
    CONNECTION_NO_PTP_INTERFACE,
    CONNECTION_BULK_INCOMPLETE,
    CONNECTION_NO_USB_CAMERA,
    CONNECTION_DEFAULT_USB_CAMERA_NAME,
    CONNECTION_FALLBACK_SONY,
    CONNECTION_FALLBACK_CANON,
    CONNECTION_FALLBACK_NIKON,
    CONNECTION_FALLBACK_FUJIFILM,
    BATTERY_BRAND_REDMI,
    BATTERY_BRAND_XIAOMI,
    BATTERY_BRAND_REALME,
    BATTERY_BRAND_ONEPLUS,
    BATTERY_BRAND_OPPO,
    BATTERY_BRAND_IQOO,
    BATTERY_BRAND_VIVO,
    BATTERY_BRAND_HUAWEI,
    BATTERY_BRAND_HONOR,
    BATTERY_BRAND_SAMSUNG,
    BATTERY_BRAND_MEIZU,
    BATTERY_BRAND_LENOVO,
    BATTERY_BRAND_MOTOROLA,
    BATTERY_BRAND_GOOGLE_PIXEL,
    BATTERY_BRAND_SONY,
    BATTERY_BRAND_ROG,
    BATTERY_BRAND_ASUS,
    BATTERY_BRAND_GENERIC,
    BATTERY_XIAOMI_STEP_1,
    BATTERY_XIAOMI_STEP_2,
    BATTERY_XIAOMI_STEP_3,
    BATTERY_XIAOMI_STEP_4,
    BATTERY_XIAOMI_STEP_5,
    BATTERY_OPPO_STEP_1,
    BATTERY_OPPO_STEP_2,
    BATTERY_OPPO_STEP_3,
    BATTERY_OPPO_STEP_4,
    BATTERY_OPPO_STEP_5,
    BATTERY_VIVO_STEP_1,
    BATTERY_VIVO_STEP_2,
    BATTERY_VIVO_STEP_3,
    BATTERY_VIVO_STEP_4,
    BATTERY_VIVO_STEP_5,
    BATTERY_HUAWEI_STEP_1,
    BATTERY_HUAWEI_STEP_2,
    BATTERY_HUAWEI_STEP_3,
    BATTERY_HUAWEI_STEP_4,
    BATTERY_HUAWEI_STEP_5,
    BATTERY_SAMSUNG_STEP_1,
    BATTERY_SAMSUNG_STEP_2,
    BATTERY_SAMSUNG_STEP_3,
    BATTERY_SAMSUNG_STEP_4,
    BATTERY_HONOR_STEP_1,
    BATTERY_HONOR_STEP_2,
    BATTERY_HONOR_STEP_3,
    BATTERY_HONOR_STEP_4,
    BATTERY_HONOR_STEP_5,
    BATTERY_MEIZU_STEP_1,
    BATTERY_MEIZU_STEP_2,
    BATTERY_MEIZU_STEP_3,
    BATTERY_MEIZU_STEP_4,
    BATTERY_LENOVO_MOTO_STEP_1,
    BATTERY_LENOVO_MOTO_STEP_2,
    BATTERY_LENOVO_MOTO_STEP_3,
    BATTERY_LENOVO_MOTO_STEP_4,
    BATTERY_PIXEL_STEP_1,
    BATTERY_PIXEL_STEP_2,
    BATTERY_PIXEL_STEP_3,
    BATTERY_PIXEL_STEP_4,
    BATTERY_SONY_STEP_1,
    BATTERY_SONY_STEP_2,
    BATTERY_SONY_STEP_3,
    BATTERY_SONY_STEP_4,
    BATTERY_ASUS_STEP_1,
    BATTERY_ASUS_STEP_2,
    BATTERY_ASUS_STEP_3,
    BATTERY_ASUS_STEP_4,
    BATTERY_GENERIC_STEP_1,
    BATTERY_GENERIC_STEP_2,
    BATTERY_GENERIC_STEP_3,
    BATTERY_GENERIC_STEP_4,
    BATTERY_GENERIC_STEP_5,
    FTP_IMPORT_UPLOAD_COMPLETED_BUT_FILE_MISSING,
    FTP_IMPORT_FINALIZATION_FAILED,
    FTP_IMPORT_UPLOAD_FINALIZATION_FAILED,
    FTP_SETTINGS_SAVED,
    FTP_PORT_INVALID,
    FTP_PORT_RANGE,
    FTP_USERNAME_REQUIRED,
    FTP_USERNAME_TOO_LONG,
    FTP_USERNAME_INVALID,
    FTP_SAVE_FAILED,
    FTP_CREDENTIALS_LOADING,
    FTP_START_FAILED,
    FTP_SAVE_PATH_DIRECTORY,
    FTP_SAVE_PATH_CREATE,
    FTP_SAVE_PATH_WRITABLE,
    FTP_SAVE_PATH_INVALID,
    FTP_SAVE_PATH_INVALID_UNKNOWN_REASON,
    PHOTO_PREVIEW_LOAD_FAILED,
    PHOTO_PREVIEW_LOAD_FAILED_GENERIC,
    TRANSFER_RECOVERY_FAILED,
    TROUBLESHOOT_VM_NO_FAILURES_TO_DIAGNOSE,
    TROUBLESHOOT_VM_RERUNNING_DIAGNOSTICS,
    TROUBLESHOOT_VM_DIAGNOSTICS_COMPLETED,
    TROUBLESHOOT_VM_NO_FAILURES_TO_AUTOFIX,
    TROUBLESHOOT_VM_FTP_MANUAL_SETUP_REQUIRED,
    TROUBLESHOOT_VM_ATTEMPTING_AUTOFIX,
    TROUBLESHOOT_VM_AUTOFIX_NO_COMPATIBLE_PATH,
    TROUBLESHOOT_VM_AUTOFIX_RESTORED,
    TROUBLESHOOT_VM_AUTOFIX_RAN_MANUAL_CHECK,
    TROUBLESHOOT_VM_AUTOFIX_STARTED,
    TROUBLESHOOT_VM_MISSING_CAMERA_INFO,
    TROUBLESHOOT_VM_RETRYING_CONNECTION,
    TROUBLESHOOT_VM_CONNECTION_RESTORED,
    TROUBLESHOOT_VM_CONNECTION_PENDING,
    TROUBLESHOOT_VM_USB_PERMISSION_GRANTED_SHORT,
    TROUBLESHOOT_VM_USB_CAMERA_REDETECTED,
    TROUBLESHOOT_VM_DIAGNOSIS_READY_TO_RECONNECT,
    PHOTO_VIEWER_NO_PREVIEWABLE_FILES,
    PHOTO_VIEWER_DOWNLOAD_STARTED,
    PHOTO_VIEWER_DOWNLOAD_CANNOT_START,
    PHOTO_VIEWER_PREPARING_SHARE,
    PHOTO_VIEWER_CANNOT_PREPARE_SHARE,
    PHOTO_VIEWER_SHARE_ORIGINAL,
    PHOTO_VIEWER_SHARE_SHEET_OPENED,
    PHOTO_VIEWER_SHARE_SHEET_UNAVAILABLE,
    PHOTO_VIEWER_DELETING_IMAGES,
    PHOTO_VIEWER_CANNOT_DELETE,
    PHOTO_VIEWER_UNABLE_TO_DELETE,
    PHOTO_VIEWER_IMAGES_DELETED,
    PHOTO_VIEWER_OOM_PREVIEW,
    SETTINGS_FEEDBACK_BODY_PROMPT,
    SETTINGS_FEEDBACK_LOG_ZIP_GENERATED,
    SETTINGS_FEEDBACK_ATTACH_ZIP,
    SETTINGS_FEEDBACK_TITLE,
    SETTINGS_FEEDBACK_PROJECT_URL_LABEL,
    SETTINGS_DEFAULT_RELEASE_NOTES,
    SETTINGS_SHARE_FEEDBACK_LOGS,
    SETTINGS_FEEDBACK_LOG_ZIP_TITLE,
    SETTINGS_FEEDBACK_LOG_ZIP_WITH_NAME,
    SETTINGS_SHARE_OR_SAVE_LOG_ZIP,
    SETTINGS_RUNTIME_LOG_FEEDBACK_SUBJECT,
    TRANSFER_VM_UNABLE_TO_START,
    HOME_CAMERA_SCAN_FAILED,
    HOME_CONNECT_CAMERA_FAILED,
    HOME_USB_CONNECT_FAILED,
    HOME_USB_CONNECTION_TIMEOUT,
    HOME_FTP_CONNECTION_TIMEOUT,
    VIEW_MODE_GRID,
    VIEW_MODE_LIST,
    VIEW_MODE_WATERFALL,
    SORT_BY_TIME,
    SORT_BY_SIZE,
    SORT_BY_NAME
}

data class LocalizedString(
    val zh: String,
    val en: String,
    val ja: String
) {
    fun resolve(language: AppLanguage): String {
        return when (language) {
            AppLanguage.CHINESE -> zh
            AppLanguage.ENGLISH -> en
            AppLanguage.JAPANESE -> ja
        }
    }
}

object AppStrings {
    val all: Map<AppStringKey, LocalizedString> = mapOf(
        AppStringKey.COMMON_BACK to LocalizedString("返回", "Back", "戻る"),
        AppStringKey.COMMON_CANCEL to LocalizedString("取消", "Cancel", "キャンセル"),
        AppStringKey.COMMON_CLEAR to LocalizedString("清空", "Clear", "クリア"),
        AppStringKey.COMMON_COPY to LocalizedString("复制", "Copy", "コピー"),
        AppStringKey.COMMON_DETAILS to LocalizedString("详情", "Details", "詳細"),
        AppStringKey.COMMON_DONE to LocalizedString("完成", "Done", "完了"),
        AppStringKey.COMMON_LESS to LocalizedString("收起", "Less", "閉じる"),
        AppStringKey.COMMON_REFRESH to LocalizedString("刷新", "Refresh", "更新"),
        AppStringKey.COMMON_RESET to LocalizedString("重置", "Reset", "リセット"),
        AppStringKey.COMMON_RETRY to LocalizedString("重试", "Retry", "再試行"),
        AppStringKey.COMMON_SAVE to LocalizedString("保存", "Save", "保存"),
        AppStringKey.COMMON_SELECTED to LocalizedString("已选择", "Selected", "選択済み"),
        AppStringKey.COMMON_START to LocalizedString("开始", "Start", "開始"),
        AppStringKey.COMMON_STOP to LocalizedString("停止", "Stop", "停止"),
        AppStringKey.COMMON_CUSTOM to LocalizedString("自定义", "Custom", "カスタム"),
        AppStringKey.COMMON_UNKNOWN to LocalizedString("未知", "Unknown", "不明"),
        AppStringKey.COMMON_UNKNOWN_ERROR to LocalizedString("未知错误", "Unknown error", "不明なエラー"),
        AppStringKey.FTP_AVERAGE_SPEED to LocalizedString("平均速度", "Average", "平均速度"),
        AppStringKey.FTP_BYTES to LocalizedString("字节", "Bytes", "バイト"),
        AppStringKey.FTP_CLEAR_RECORDS_BODY to LocalizedString(
            "清空 FTP 接收列表与传输记录？",
            "Clear FTP receive list and records?",
            "FTP 受信リストと転送記録をクリアしますか？"
        ),
        AppStringKey.FTP_CLEAR_RECORDS_TITLE to LocalizedString("清空 FTP 记录", "Clear FTP records", "FTP 記録をクリア"),
        AppStringKey.FTP_CONFIG_HINT to LocalizedString(
            "启动前确认 FTP 参数，下方为实际配置。",
            "Confirm FTP settings below before start.",
            "開始前に FTP 設定を確認。下に適用内容を表示。"
        ),
        AppStringKey.FTP_CONFIG_PREVIEW_SAVE to LocalizedString("保存位置", "Save", "保存先"),
        AppStringKey.FTP_CONFIG_PREVIEW_SERVER to LocalizedString("服务器", "Server", "サーバー"),
        AppStringKey.FTP_CONFIG_PREVIEW_USER to LocalizedString("用户", "User", "ユーザー"),
        AppStringKey.FTP_CONFIG_PREVIEW_PASSWORD to LocalizedString("密码", "Password", "パスワード"),
        AppStringKey.FTP_CREDENTIALS_COPIED to LocalizedString("FTP 参数已复制", "FTP settings copied", "FTP 設定をコピーしました"),
        AppStringKey.FTP_DATA_PORTS to LocalizedString("数据端口", "Data ports", "データポート"),
        AppStringKey.FTP_FILE to LocalizedString("文件", "File", "ファイル"),
        AppStringKey.FTP_FILES to LocalizedString("文件", "Files", "ファイル数"),
        AppStringKey.FTP_MODE to LocalizedString("模式", "Mode", "モード"),
        AppStringKey.FTP_NETWORK to LocalizedString("网络", "Network", "ネットワーク"),
        AppStringKey.FTP_NO_RECEIVED_IMAGES to LocalizedString("暂无图像", "No images yet", "画像はまだありません"),
        AppStringKey.FTP_PASSWORD to LocalizedString("密码", "Password", "パスワード"),
        AppStringKey.FTP_PASSWORD_STRENGTH_STRONG to LocalizedString("%d 位 / 强", "%d chars / strong", "%d 文字 / 強"),
        AppStringKey.FTP_PASSWORD_STRENGTH_VALID to LocalizedString("%d 位 / 可用", "%d chars / valid", "%d 文字 / 有効"),
        AppStringKey.FTP_PASSWORD_STRENGTH_WEAK to LocalizedString("%d 位 / 偏弱", "%d chars / weak", "%d 文字 / 弱い"),
        AppStringKey.FTP_PEAK_SPEED to LocalizedString("峰值速度", "Peak", "ピーク"),
        AppStringKey.FTP_PROGRESS to LocalizedString("进度", "Progress", "進捗"),
        AppStringKey.FTP_RECEIVE_TITLE to LocalizedString("FTP 接收", "FTP Receive", "FTP 受信"),
        AppStringKey.FTP_RECEIVED to LocalizedString("已接收", "Received", "受信済み"),
        AppStringKey.FTP_RECEIVING to LocalizedString("正在接收", "Receiving", "受信中"),
        AppStringKey.FTP_RESET_BODY_NEXT_START to LocalizedString(
            "将生成新默认密码，下次启动 FTP 时生效。",
            "New default FTP password applies on next start.",
            "新しい既定パスワードを生成し、次回開始時に使用。"
        ),
        AppStringKey.FTP_RESET_BODY_RESTART_REQUIRED to LocalizedString(
            "将生成新默认密码，需重启 FTP 后生效。",
            "New default FTP password; restart FTP to apply.",
            "新しい既定パスワードを生成。反映には再起動が必要。"
        ),
        AppStringKey.FTP_RESET_TITLE to LocalizedString("重置 FTP 凭据", "Reset FTP credentials", "FTP 認証情報をリセット"),
        AppStringKey.FTP_SAVE_FOLDER to LocalizedString("保存文件夹", "Save folder", "保存フォルダー"),
        AppStringKey.FTP_SAVE_PATH to LocalizedString("保存位置", "Save Path", "保存先"),
        AppStringKey.FTP_SERVER to LocalizedString("FTP 服务器", "FTP Server", "FTP サーバー"),
        AppStringKey.FTP_START to LocalizedString("启动 FTP", "Start FTP", "FTP を開始"),
        AppStringKey.FTP_STATUS to LocalizedString("状态", "Status", "状態"),
        AppStringKey.FTP_STOP to LocalizedString("停止 FTP", "Stop FTP", "FTP を停止"),
        AppStringKey.FTP_TRANSFER_DONE to LocalizedString("已完成", "Done", "完了"),
        AppStringKey.FTP_UNABLE_NETWORK_ADDRESS to LocalizedString(
            "无法获取手机网络地址，请检查网络后重试。",
            "Cannot get phone network address. Check network and retry.",
            "端末のネットワークアドレスを特定できません。接続を確認して再試行。"
        ),
        AppStringKey.FTP_UNTITLED_FILE to LocalizedString("未命名文件", "Untitled file", "名称未設定ファイル"),
        AppStringKey.FTP_USER to LocalizedString("用户", "User", "ユーザー"),
        AppStringKey.FTP_PORT to LocalizedString("端口", "Port", "ポート"),
        AppStringKey.FTP_CONCURRENCY to LocalizedString("并发", "Concurrency", "同時接続"),
        AppStringKey.FTP_STABILITY to LocalizedString("稳定性", "Stability", "安定性"),
        AppStringKey.FTP_SPEED to LocalizedString("速度", "Speed", "速度"),
        AppStringKey.FTP_WAITING_FOR_DATA to LocalizedString("等待数据", "Waiting for data", "データ待機中"),
        AppStringKey.FTP_LOW_THROUGHPUT to LocalizedString("吞吐偏低", "Low throughput", "スループット低下"),
        AppStringKey.FTP_UNSTABLE_THROUGHPUT to LocalizedString("吞吐不稳定", "Unstable throughput", "スループット不安定"),
        AppStringKey.FTP_STALLED to LocalizedString("传输停滞", "Stalled", "停止中"),
        AppStringKey.FTP_NORMAL to LocalizedString("正常", "Normal", "正常"),
        AppStringKey.BACKUP_DB_NOT_OPEN to LocalizedString("数据库未打开", "Database is not open", "データベースが開いていません"),
        AppStringKey.BACKUP_DB_FILE_NOT_FOUND to LocalizedString("数据库文件不存在", "Database file not found", "データベースファイルが見つかりません"),
        AppStringKey.BACKUP_DB_FILE_TOO_LARGE to LocalizedString("数据库文件过大（超过 100 MB）", "Database file too large (over 100 MB)", "データベースファイルが大きすぎます（100 MB超）"),
        AppStringKey.BACKUP_ENCRYPTION_FAILED to LocalizedString("加密备份失败", "Backup encryption failed", "バックアップの暗号化に失敗しました"),
        AppStringKey.BACKUP_FAILED_RETRY to LocalizedString("备份失败，请重试。", "Backup failed. Please retry.", "バックアップに失敗しました。再試行してください。"),
        AppStringKey.BACKUP_FILE_INVALID to LocalizedString("备份文件无效", "Invalid backup file", "無効なバックアップファイル"),
        AppStringKey.BACKUP_FILE_TOO_LARGE to LocalizedString("备份文件过大（超过 100 MB）", "Backup file too large (over 100 MB)", "バックアップファイルが大きすぎます（100 MB超）"),
        AppStringKey.BACKUP_FILE_READ_ERROR to LocalizedString("无法读取备份文件", "Cannot read backup file", "バックアップファイルを読み込めません"),
        AppStringKey.BACKUP_DECRYPTION_FAILED to LocalizedString("解密备份失败", "Backup decryption failed", "バックアップの復号に失敗しました"),
        AppStringKey.BACKUP_RESTORED_DB_INVALID to LocalizedString("恢复的数据库文件无效", "Restored database file is invalid", "復元されたデータベースファイルが無効"),
        AppStringKey.BACKUP_RESTORE_FAILED_ROLLBACK to LocalizedString("恢复失败，已回滚到原数据库。", "Restore failed. Rolled back to original database.", "復元に失敗しました。元のデータベースにロールバックしました。"),
        AppStringKey.BACKUP_IMPORT_FAILED to LocalizedString("备份文件导入失败，请检查文件是否有效。", "Backup import failed. Check if the file is valid.", "バックアップファイルのインポートに失敗しました。ファイルが有効か確認してください。"),
        AppStringKey.BACKUP_FILE_FORMAT_INVALID to LocalizedString("无效的备份文件格式", "Invalid backup file format", "無効なバックアップファイル形式"),
        AppStringKey.BACKUP_VALIDATION_FAILED to LocalizedString("验证失败", "Validation failed", "検証失敗"),
        AppStringKey.TROUBLESHOOT_SUMMARY_GENERATED to LocalizedString(
            "已生成 %s %s 排查建议。",
            "Generated %s %s troubleshooting suggestions.",
            "%s %s のトラブルシューティング提案を生成しました。"
        ),
        AppStringKey.TROUBLESHOOT_RECOMMENDED_MODE_TITLE to LocalizedString("推荐模式", "Recommended mode", "推奨モード"),
        AppStringKey.TROUBLESHOOT_RECOMMENDED_MODE_DESC to LocalizedString(
            "切换到 %s 模式后重连，再浏览或传输。",
            "Switch the camera to %s, reconnect it, then retry browsing or transfer.",
            "カメラを %s に切り替え、再接続してからブラウズまたは転送を再試行してください。"
        ),
        AppStringKey.TROUBLESHOOT_BRAND_TROUBLESHOOT_TITLE to LocalizedString("%s 排查", "%s troubleshooting", "%s トラブルシューティング"),
        AppStringKey.TROUBLESHOOT_SWITCH_TRANSFER_MODE_TITLE to LocalizedString("切换传输模式", "Switch transfer mode", "互換性のある転送モードに切り替え"),
        AppStringKey.TROUBLESHOOT_SWITCH_TRANSFER_MODE_DESC to LocalizedString(
            "先试 MTP/PTP 模式，再重连相机。",
            "Try MTP or PTP file-transfer mode first, then reconnect the camera.",
            "まず MTP または PTP ファイル転送モードを試し、カメラを再接続してください。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ALLOW_ACCESS_TITLE to LocalizedString("允许 USB 访问", "Allow USB access", "USB アクセスを許可"),
        AppStringKey.TROUBLESHOOT_USB_ACCESS_GRANTED_DESC to LocalizedString(
            "已允许访问此 USB 设备。",
            "PixGo already has access to this USB device.",
            "PixGo はこの USB デバイスへのアクセスを許可されています。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ACCESS_NOT_GRANTED_DESC to LocalizedString(
            "重新插入相机，并在弹窗中允许 PixGo。",
            "Reconnect the camera and choose Allow in the system prompt.",
            "カメラを再接続し、システムの確認画面で PixGo を許可してください。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ACCESS_GRANTED_ACTION to LocalizedString("已允许访问", "Access allowed", "アクセス許可済み"),
        AppStringKey.TROUBLESHOOT_USB_ACCESS_WAIT_ACTION to LocalizedString("等待系统弹窗", "Wait for system prompt", "システム確認を待機"),
        AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_TITLE to LocalizedString("切换相机模式", "Switch camera mode", "カメラモードを切り替え"),
        AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_DESC to LocalizedString(
            "相机菜单选 %s，切换后重新插拔。",
            "Set %s on the camera, then replug once.",
            "カメラメニューで %s を選び、いったん抜き差ししてください。"
        ),
        AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_ACTION to LocalizedString("设为 %s", "Set to %s", "%s に設定"),
        AppStringKey.TROUBLESHOOT_USB_CHECK_ENDPOINTS_TITLE to LocalizedString("检查 USB 端点", "Check USB endpoints", "USB 転送エンドポイントを確認"),
        AppStringKey.TROUBLESHOOT_USB_CHECK_CABLE_TITLE to LocalizedString("检查数据线/OTG", "Check cable/OTG", "ケーブルと OTG アダプターを確認"),
        AppStringKey.TROUBLESHOOT_USB_CHECK_CABLE_DESC to LocalizedString(
            "请用支持数据的 USB 线/OTG，勿用仅充电线。",
            "Use a data USB cable/OTG, not charge-only.",
            "充電専用ケーブルではなく、データ転送対応の USB ケーブルと OTG アダプターを使用してください。"
        ),
        AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_TITLE to LocalizedString("保持 FTP 接收开启", "Keep FTP receive open", "携帯電話の FTP レシーバーを開いたままにする"),
        AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_DESC to LocalizedString(
            "停留在 FTP 接收页，并在相机输入显示地址。",
            "Stay on FTP receive and enter the shown address on the camera.",
            "PixGo を FTP 受信画面に維持し、カメラに表示されたアドレスを入力してください。"
        ),
        AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_ACTION to LocalizedString("打开 FTP 接收页", "Open FTP receive", "FTP 受信画面を開く"),
        AppStringKey.TROUBLESHOOT_FTP_CHECK_NETWORK_TITLE to LocalizedString("检查网络连通性", "Check network reachability", "ネットワーク到達性を確認"),
        AppStringKey.TROUBLESHOOT_FTP_CHECK_NETWORK_DESC to LocalizedString(
            "确保相机与手机同网，且端口未被拦截。",
            "Keep camera and phone on the same network; unblock the port.",
            "カメラと携帯電話が同じネットワークに接続されていることを確認し、ルーター、ファイアウォール、または OS の制限がターゲットポートをブロックしていないことを確認してください。"
        ),
        AppStringKey.TROUBLESHOOT_OTHER_BRAND_DETECTED to LocalizedString(
            "检测到 %s 设备，已切到通用排查。",
            "Detected a %s device. Switched to the generic transfer troubleshooting flow.",
            "%s デバイスを検出しました。一般的な転送トラブルシューティングフローに切り替えました。"
        ),
        AppStringKey.TROUBLESHOOT_OTHER_BRAND_NO_USB_CAMERA to LocalizedString(
            "未检测到 USB 相机，已切到通用排查。",
            "No USB camera yet. Switched to generic USB troubleshooting.",
            "USB カメラはまだ検出されていません。一般的な USB トラブルシューティングフローに切り替えました。"
        ),
        AppStringKey.TROUBLESHOOT_OTHER_BRAND_USB_DETECTED to LocalizedString(
            "已检测到 USB 设备，已切到通用排查。",
            "A USB device was detected. Switched to the generic USB troubleshooting flow.",
            "USB デバイスが検出されました。一般的な USB トラブルシューティングフローに切り替えました。"
        ),
        AppStringKey.TROUBLESHOOT_OTHER_BRAND_GENERIC to LocalizedString(
            "已切到通用连接排查。",
            "Switched to generic connection troubleshooting.",
            "一般的な接続トラブルシューティングフローに切り替えました。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_PERMISSION_PENDING to LocalizedString(
            "连接权限待确认。",
            "Connection permission needs confirmation.",
            "接続権限の確認が必要です。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_FIRMWARE_COMPAT to LocalizedString(
            "固件兼容性可能仍在限制连接。",
            "Firmware may still limit this connection.",
            "ファームウェアの互換性がこの接続パスを制限している可能性があります。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_USB_NOT_READY to LocalizedString(
            "USB 通道尚未就绪。",
            "USB transport is not ready yet.",
            "USB 転送経路はまだ準備できていません。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_NETWORK_PROBLEM to LocalizedString(
            "网络连通性可能仍有问题。",
            "Network reachability may still be incorrect.",
            "ネットワークの到達性が正しくない可能性があります。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_BATTERY_BACKGROUND to LocalizedString(
            "省电/后台限制可能仍在中断连接。",
            "Battery/background limits may still interrupt the connection.",
            "省電力最適化またはバックグラウンド制限が接続を中断している可能性があります。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_USB_NEEDS_DIAGNOSIS to LocalizedString(
            "USB 传输路径仍需诊断。",
            "USB transfer path still needs diagnosis.",
            "USB 転送パスの診断がまだ必要です。"
        ),
        AppStringKey.TROUBLESHOOT_ISSUE_FTP_NEEDS_VERIFICATION to LocalizedString(
            "FTP 接收器、网络路径或目标仍需验证。",
            "FTP receiver, network, or destination still needs check.",
            "FTP レシーバー、ネットワークパス、または宛先の確認がまだ必要です。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ISSUE_PERMISSION_NOT_GRANTED to LocalizedString(
            "Android USB 权限未授予。",
            "Android USB permission is not granted.",
            "Android USB 権限が付与されていません。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ISSUE_NO_PTP_INTERFACE to LocalizedString(
            "未检测到相机/PTP 接口。",
            "Camera/PTP interface was not detected.",
            "カメラ/PTP インターフェースが検出されませんでした。"
        ),
        AppStringKey.TROUBLESHOOT_USB_ISSUE_BULK_INCOMPLETE to LocalizedString(
            "批量端点不完整。",
            "Bulk transfer endpoints are incomplete.",
            "バルク転送エンドポイントが不完全です。"
        ),
        AppStringKey.TROUBLESHOOT_DETAIL_USB_PERMISSION_GRANTED to LocalizedString("USB 权限：已授予", "USB permission: granted", "USB 権限：付与済み"),
        AppStringKey.TROUBLESHOOT_DETAIL_USB_PERMISSION_MISSING to LocalizedString("USB 权限：缺失", "USB permission: missing", "USB 権限：不足"),
        AppStringKey.TROUBLESHOOT_DETAIL_VENDOR_PRODUCT to LocalizedString("厂商/产品：%s", "Vendor/Product: %s", "ベンダー/プロダクト：%s"),
        AppStringKey.TROUBLESHOOT_DETAIL_BULK_ENDPOINTS to LocalizedString(
            "批量端点：输入 %s，输出 %s",
            "Bulk endpoints: IN %s, OUT %s",
            "バルクエンドポイント：IN %s、OUT %s"
        ),
        AppStringKey.TROUBLESHOOT_DETAIL_INTERFACE_CLASSES to LocalizedString("接口类：%s", "Interface classes: %s", "インターフェースクラス：%s"),
        AppStringKey.TROUBLESHOOT_DETAIL_PTP_DETECTED to LocalizedString("已检测到 PTP 接口。", "PTP interface detected.", "PTP インターフェースが検出されました。"),
        AppStringKey.TROUBLESHOOT_DETAIL_PTP_NOT_DETECTED to LocalizedString("未检测到 PTP 接口。", "PTP interface not detected.", "PTP インターフェースが検出されませんでした。"),
        AppStringKey.TROUBLESHOOT_STATE_USB_PERMISSION_MISSING to LocalizedString("USB 权限缺失", "USB permission is missing", "USB 権限不足"),
        AppStringKey.TROUBLESHOOT_STATE_NO_PTP_CLASS to LocalizedString("无兼容静态图像/PTP 接口", "No compatible still-image/PTP class interface", "互換性のあるスチルイメージ/PTP クラスインターフェースなし"),
        AppStringKey.TROUBLESHOOT_STATE_BULK_INCOMPLETE to LocalizedString("批量端点不完整", "Bulk IN/OUT endpoints are incomplete", "バルク IN/OUT エンドポイントが不完全"),
        AppStringKey.TROUBLESHOOT_STATE_USB_READY to LocalizedString("USB 传输诊断看起来就绪", "USB transport diagnostics look ready", "USB 転送診断は準備完了のようです"),
        AppStringKey.TROUBLESHOOT_STEP_DESC_ALLOW_USB_PERMISSION to LocalizedString(
            "打开相机前请允许 USB 权限弹窗。",
            "Allow USB permission before opening the camera.",
            "カメラを開く前に、Android USB 権限プロンプトを許可してください。"
        ),
        AppStringKey.TROUBLESHOOT_STEP_DESC_NO_PTP_INTERFACE to LocalizedString(
            "设备未暴露相机/PTP 接口，请切到 PC Remote/MTP/PTP。",
            "The device does not expose a camera/PTP interface. Switch the camera to PC Remote, MTP, or PTP mode.",
            "デバイスはカメラ/PTP インターフェースを公開していません。カメラを PC リモート、MTP、または PTP モードに切り替えてください。"
        ),
        AppStringKey.TROUBLESHOOT_STEP_DESC_BULK_INCOMPLETE to LocalizedString(
            "批量端点不完整，请换数据线或 USB 模式。",
            "Bulk IN/OUT incomplete. Try a data cable or another USB mode.",
            "デバイスに完全なバルク IN/OUT 転送チャネルがありません。データ転送対応ケーブルまたは別の USB カメラモードをお試しください。"
        ),
        AppStringKey.TROUBLESHOOT_STEP_DESC_USB_LOOKS_OK to LocalizedString(
            "USB 端点、权限和接口类看起来正常。接下来请检查相机模式和系统限制。",
            "USB endpoints/permission look OK. Check camera mode and OS limits next.",
            "USB エンドポイント、権限、インターフェースクラスは正常です。次にカメラモードと OS の制限を確認してください。"
        ),
        AppStringKey.TROUBLESHOOT_STEP_DESC_CURRENT_STATE to LocalizedString(" 当前状态：%s。", " Current state: %s.", " 現在の状態：%s。"),
        AppStringKey.TROUBLESHOOT_ACTION_GRANT_USB to LocalizedString("授权 USB", "Grant USB access", "USB アクセスを許可"),
        AppStringKey.TROUBLESHOOT_ACTION_SWITCH_USB_MODE to LocalizedString("切换相机 USB 模式", "Switch camera USB mode", "カメラの USB モードを切り替え"),
        AppStringKey.TROUBLESHOOT_ACTION_CHANGE_CABLE to LocalizedString("更换数据线或 USB 模式", "Change cable or USB mode", "ケーブルまたは USB モードを変更"),
        AppStringKey.TROUBLESHOOT_ACTION_USB_READY to LocalizedString("USB 传输正常", "USB transport ready", "USB 転送準備完了"),
        AppStringKey.TROUBLESHOOT_SONY_FTP_RECEIVER to LocalizedString("手机端 FTP 接收器", "Phone-side FTP receiver", "スマートフォン側FTPレシーバー"),
        AppStringKey.TROUBLESHOOT_OTHER_CANON_NOT_MTP to LocalizedString("相机未处于 MTP/PTP 模式", "Camera is not in MTP/PTP mode", "カメラがMTP/PTPモードではありません"),
        AppStringKey.TROUBLESHOOT_OTHER_PERMISSION_MISSING to LocalizedString("Android 存储或 USB 权限缺失", "Android storage or USB permission is missing", "AndroidストレージまたはUSB権限が不足しています"),
        AppStringKey.TROUBLESHOOT_OTHER_CANON_SWITCH_MODE to LocalizedString("将 Canon 相机切换到 MTP 或 PTP 模式，然后重新连接。", "Switch the Canon camera to MTP or PTP mode, then reconnect it.", "CanonカメラをMTPまたはPTPモードに切り替え、再接続してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_REPLUG_GRANT_USB to LocalizedString("重新连接数据线，并在 Android 权限弹窗中允许 PixGo。", "Replug the data cable and allow PixGo when prompted.", "データケーブルを再接続し、Android権限プロンプトでPixGoを許可してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_NIKON_USB_MODE_WRONG to LocalizedString("USB 传输模式设置不正确", "USB transfer mode is not set correctly", "USB転送モードが正しく設定されていません"),
        AppStringKey.TROUBLESHOOT_OTHER_CONNECTION_UNSTABLE to LocalizedString("检测到相机连接但不稳定", "Camera connection is detected but unstable", "カメラ接続が検出されましたが不安定です"),
        AppStringKey.TROUBLESHOOT_OTHER_NIKON_SWITCH_PTP to LocalizedString("将 Nikon 相机 USB 模式切换到 PTP 并重试。", "Switch the Nikon camera USB mode to PTP and retry.", "NikonカメラのUSBモードをPTPに切り替えて再試行してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_NOT_CHARGE_ONLY to LocalizedString("确认相机未处于仅充电模式，然后重新连接数据线。", "Ensure not charge-only mode, then reconnect.", "カメラが充電専用モードでないことを確認し、ケーブルを再接続してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_FUJI_RAW_LIMITED to LocalizedString("RAW 预览兼容性有限", "RAW preview compatibility is limited", "RAWプレビューの互換性が制限されています"),
        AppStringKey.TROUBLESHOOT_OTHER_MODE_MISMATCH_TRANSFER to LocalizedString("连接模式可能与文件传输不匹配", "Connection mode may not match file transfer", "接続モードがファイル転送と一致しない可能性があります"),
        AppStringKey.TROUBLESHOOT_OTHER_FUJI_USE_MTP to LocalizedString("使用 USB MTP 模式浏览 Fujifilm 文件。", "Use USB MTP mode for Fujifilm file browsing.", "FujifilmファイルのブラウズにはUSB MTPモードを使用してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_DISABLE_NETWORK_USB to LocalizedString("如果连接不稳定，关闭相机网络控制并重新连接 USB。", "If unstable, disable camera network control and reconnect USB.", "接続が不安定な場合は、カメラのネットワーク制御を無効にしてUSBを再接続してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_PANA_MODE_MISMATCH_BROWSE to LocalizedString("USB 模式与文件浏览不匹配", "USB mode does not match file browsing", "USBモードがファイルブラウズと一致しません"),
        AppStringKey.TROUBLESHOOT_OTHER_NETWORK_CONFLICT_USB to LocalizedString("网络控制模式可能与 USB 传输冲突", "Network control mode may conflict with USB transfer", "ネットワーク制御モードがUSB転送と競合する可能性があります"),
        AppStringKey.TROUBLESHOOT_OTHER_PANA_SELECT_MTP to LocalizedString("在 Panasonic 相机上选择 USB 文件传输或 MTP 模式。", "Select USB file transfer or MTP mode on the Panasonic camera.", "PanasonicカメラでUSBファイル転送またはMTPモードを選択してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_DISABLE_REMOTE_RECONNECT to LocalizedString("重新连接 USB 前关闭网络远程控制。", "Disable network remote control before USB reconnect.", "USBを再接続する前にネットワークリモートコントロールを無効にしてください。"),
        AppStringKey.TROUBLESHOOT_OTHER_OLYMPUS_DETECT_UNSTABLE to LocalizedString("设备检测不稳定", "Device detection is unstable", "デバイス検出が不安定です"),
        AppStringKey.TROUBLESHOOT_OTHER_NOT_TRANSFER_MODE to LocalizedString("相机未处于兼容的文件传输模式", "Camera is not in a compatible file-transfer mode", "カメラが互換性のあるファイル転送モードではありません"),
        AppStringKey.TROUBLESHOOT_OTHER_OLYMPUS_ENABLE_MTP to LocalizedString("在 Olympus 相机上启用 MTP 模式，然后重新连接。", "Enable MTP mode on the Olympus camera, then reconnect it.", "OlympusカメラでMTPモードを有効にし、再接続してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_GRANT_USB_KEEP_MODE to LocalizedString("重新授予 USB 访问权限，并保持相机在文件传输界面。", "Grant USB again and keep the camera on file-transfer mode.", "USBアクセスを再許可し、カメラをファイル転送画面に維持してください。"),
        AppStringKey.TROUBLESHOOT_OTHER_TRY_MTP_PTP to LocalizedString("先尝试 USB MTP 或 PTP 模式。", "Try USB MTP or PTP mode first.", "まずUSB MTPまたはPTPモードをお試しください。"),
        AppStringKey.TROUBLESHOOT_OTHER_RECONNECT_GRANT_DATA_CABLE to LocalizedString("重新连接，授予 Android USB 访问权限，并确认数据线支持数据传输。", "Reconnect, allow USB access, and use a data cable.", "再接続し、Android USBアクセスを許可し、ケーブルがデータ転送に対応していることを確認してください。"),
        AppStringKey.TRANSFER_CANCELLED to LocalizedString("已取消传输。", "Transfer cancelled.", "転送がキャンセルされました。"),
        AppStringKey.TRANSFER_CURRENT_FILE to LocalizedString("当前文件", "Current file", "現在のファイル"),
        AppStringKey.TRANSFER_USB_READ_FAILED to LocalizedString("USB 传输失败：无法从相机读取\"%s\"。请保持相机 USB 连接，确认相机未休眠后重试。", "USB transfer failed: cannot read \"%s\" from camera. Keep the camera USB connected and ensure it is not in sleep mode, then retry.", "USB転送失敗：カメラから\"%s\"を読み取れません。カメラのUSB接続を維持し、スリープモードでないことを確認してからリトライしてください。"),
        AppStringKey.TRANSFER_USB_STORAGE_READ_FAILED to LocalizedString("USB 存储传输失败：无法读取\"%s\"。请重新连接相机或存储卡后重试。", "USB storage transfer failed: cannot read \"%s\". Reconnect the camera or memory card and retry.", "USBストレージ転送失敗：\"%s\"を読み取れません。カメラまたはメモリーカードを再接続してからリトライしてください。"),
        AppStringKey.TRANSFER_COPY_FAILED to LocalizedString("传输失败：无法复制\"%s\"。请检查连接和存储空间后重试。", "Transfer failed: cannot copy \"%s\". Check connection and storage, then retry.", "転送失敗：\"%s\"をコピーできません。接続とストレージを確認してからリトライしてください。"),
        AppStringKey.TRANSFER_INSUFFICIENT_STORAGE to LocalizedString("手机存储空间不足，无法继续传输。", "Insufficient phone storage. Cannot continue transfer.", "フォンのストレージ容量が不足しているため、転送を続行できません。"),
        AppStringKey.TRANSFER_INTEGRITY_CHECK_FAILED to LocalizedString("文件完整性校验失败，请重新传输。", "Integrity check failed. Please re-transfer.", "ファイルの整合性検証に失敗しました。再転送してください。"),
        AppStringKey.TRANSFER_FAILED_WITH_MESSAGE to LocalizedString("传输失败：%s", "Transfer failed: %s", "転送失敗：%s"),
        AppStringKey.CONNECTION_FTP_WORKFLOW_ONLY to LocalizedString(
            "FTP 接收是手机端工作流，不通过相机连接打开。",
            "FTP receive is a phone-side workflow and is not opened through camera connection.",
            "FTP 受信はスマートフォン側のワークフローであり、カメラ接続から開くものではありません。"
        ),
        AppStringKey.CONNECTION_FTP_RECEIVER_FALLBACK to LocalizedString("FTP 接收器", "FTP receiver", "FTP レシーバー"),
        AppStringKey.CONNECTION_USB_FAILED to LocalizedString("USB 连接失败。", "USB connection failed.", "USB 接続に失敗しました。"),
        AppStringKey.CONNECTION_USB_PERMISSION_DENIED to LocalizedString("已拒绝 USB 相机设备的权限。", "USB camera permission denied.", "USB カメラの権限が拒否されました。"),
        AppStringKey.CONNECTION_NO_USB_DEVICE to LocalizedString(
            "未检测到 USB 设备。请用数据线或 OTG 转接头连接相机。",
            "No USB device was detected. Connect the camera with a data cable or OTG adapter.",
            "USB デバイスが検出されませんでした。データケーブルまたは OTG アダプターでカメラを接続してください。"
        ),
        AppStringKey.CONNECTION_NO_PTP_INTERFACE to LocalizedString(
            "检测到 USB 设备，但未暴露相机/PTP 接口。请将相机切换到 PC Remote、MTP 或 PTP 模式，然后重新连接。",
            "No camera/PTP interface. Switch to PC Remote/MTP/PTP, then reconnect.",
            "USB デバイスは検出されましたが、カメラ/PTP インターフェースが公開されていません。カメラを PC リモート、MTP、または PTP モードに切り替えて再接続してください。"
        ),
        AppStringKey.CONNECTION_BULK_INCOMPLETE to LocalizedString(
            "检测到 USB 设备，但所需的批量输入/输出传输不完整。请更改相机 USB 模式、数据线或 OTG 转接头后重新连接。",
            "A USB device was detected, but the required bulk IN/OUT transport is incomplete. Change the camera USB mode, cable, or OTG adapter, then reconnect.",
            "USB デバイスは検出されましたが、必要なバルク IN/OUT 転送が不完全です。カメラの USB モード、ケーブル、または OTG アダプターを変更して再接続してください。"
        ),
        AppStringKey.CONNECTION_NO_USB_CAMERA to LocalizedString("未检测到 USB 相机。", "No USB camera was detected.", "USB カメラは検出されませんでした。"),
        AppStringKey.CONNECTION_DEFAULT_USB_CAMERA_NAME to LocalizedString("USB 相机", "USB Camera", "USB カメラ"),
        AppStringKey.CONNECTION_FALLBACK_SONY to LocalizedString("索尼 USB 相机", "Sony USB Camera", "ソニー USB カメラ"),
        AppStringKey.CONNECTION_FALLBACK_CANON to LocalizedString("佳能 USB 相机", "Canon USB Camera", "キヤノン USB カメラ"),
        AppStringKey.CONNECTION_FALLBACK_NIKON to LocalizedString("尼康 USB 相机", "Nikon USB Camera", "ニコン USB カメラ"),
        AppStringKey.CONNECTION_FALLBACK_FUJIFILM to LocalizedString("富士 USB 相机", "Fujifilm USB Camera", "フジフイルム USB カメラ"),
        AppStringKey.BATTERY_BRAND_REDMI to LocalizedString("Redmi", "Redmi", "Redmi"),
        AppStringKey.BATTERY_BRAND_XIAOMI to LocalizedString("小米", "Xiaomi", "Xiaomi"),
        AppStringKey.BATTERY_BRAND_REALME to LocalizedString("realme 真我", "realme", "realme"),
        AppStringKey.BATTERY_BRAND_ONEPLUS to LocalizedString("一加", "OnePlus", "OnePlus"),
        AppStringKey.BATTERY_BRAND_OPPO to LocalizedString("OPPO", "OPPO", "OPPO"),
        AppStringKey.BATTERY_BRAND_IQOO to LocalizedString("iQOO", "iQOO", "iQOO"),
        AppStringKey.BATTERY_BRAND_VIVO to LocalizedString("vivo", "vivo", "vivo"),
        AppStringKey.BATTERY_BRAND_HUAWEI to LocalizedString("华为", "HUAWEI", "HUAWEI"),
        AppStringKey.BATTERY_BRAND_HONOR to LocalizedString("荣耀", "HONOR", "HONOR"),
        AppStringKey.BATTERY_BRAND_SAMSUNG to LocalizedString("三星", "Samsung", "Samsung"),
        AppStringKey.BATTERY_BRAND_MEIZU to LocalizedString("魅族", "MEIZU", "MEIZU"),
        AppStringKey.BATTERY_BRAND_LENOVO to LocalizedString("联想", "Lenovo", "Lenovo"),
        AppStringKey.BATTERY_BRAND_MOTOROLA to LocalizedString("motorola", "Motorola", "Motorola"),
        AppStringKey.BATTERY_BRAND_GOOGLE_PIXEL to LocalizedString("Google Pixel", "Google Pixel", "Google Pixel"),
        AppStringKey.BATTERY_BRAND_SONY to LocalizedString("索尼", "Sony", "ソニー"),
        AppStringKey.BATTERY_BRAND_ROG to LocalizedString("ROG", "ROG", "ROG"),
        AppStringKey.BATTERY_BRAND_ASUS to LocalizedString("华硕", "ASUS", "ASUS"),
        AppStringKey.BATTERY_BRAND_GENERIC to LocalizedString("Android", "Android", "Android"),
        AppStringKey.BATTERY_XIAOMI_STEP_1 to LocalizedString(
            "打开“设置 > 应用设置 > 应用管理”，找到 PixGo。",
            "Open \"Settings > App Settings > App Management\" and find PixGo.",
            "「設定 > アプリ設定 > アプリ管理」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_XIAOMI_STEP_2 to LocalizedString(
            "进入“省电策略”，选择“不限制”。",
            "Go to \"Battery Saver Policy\" and select \"Unrestricted\".",
            "「省電力ポリシー」に入り、「制限なし」を選択してください。"
        ),
        AppStringKey.BATTERY_XIAOMI_STEP_3 to LocalizedString(
            "为 PixGo 打开“自启动”。",
            "Enable \"Auto-start\" for PixGo.",
            "PixGoの「自動起動」をオンにしてください。"
        ),
        AppStringKey.BATTERY_XIAOMI_STEP_4 to LocalizedString(
            "允许 PixGo 所需的后台运行权限。",
            "Allow background-run permissions for PixGo.",
            "PixGoに必要なバックグラウンド実行権限を許可してください。"
        ),
        AppStringKey.BATTERY_XIAOMI_STEP_5 to LocalizedString(
            "如果系统支持，请在最近任务中锁定 PixGo。",
            "If the system supports it, lock PixGo in recent tasks.",
            "システムがサポートしている場合、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_OPPO_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > 更多设置”，找到 PixGo。",
            "Open \"Settings > Battery > More Settings\" and find PixGo.",
            "「設定 > バッテリー > その他の設定」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_OPPO_STEP_2 to LocalizedString(
            "关闭 PixGo 的后台冻结。",
            "Turn off background freezing for PixGo.",
            "PixGoのバックグラウンド凍結をオフにしてください。"
        ),
        AppStringKey.BATTERY_OPPO_STEP_3 to LocalizedString(
            "关闭 PixGo 的自动省电优化。",
            "Turn off auto power-saving optimization for PixGo.",
            "PixGoの自動省電力最適化をオフにしてください。"
        ),
        AppStringKey.BATTERY_OPPO_STEP_4 to LocalizedString(
            "在应用管理中允许自启动。",
            "Allow auto-start in App Management.",
            "アプリ管理で自動起動を許可してください。"
        ),
        AppStringKey.BATTERY_OPPO_STEP_5 to LocalizedString(
            "如果系统支持，请在最近任务中锁定 PixGo。",
            "If the system supports it, lock PixGo in recent tasks.",
            "システムがサポートしている場合、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_VIVO_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > 后台高耗电管理”，找到 PixGo。",
            "Open \"Settings > Battery > Background High Power Consumption Management\" and find PixGo.",
            "「設定 > バッテリー > バックグラウンド高消費電力管理」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_VIVO_STEP_2 to LocalizedString(
            "允许 PixGo 高后台耗电运行。",
            "Allow high background power use for PixGo.",
            "PixGoのバックグラウンド高消費電力での実行を許可してください。"
        ),
        AppStringKey.BATTERY_VIVO_STEP_3 to LocalizedString(
            "在 i 管家 > 应用管理 > 权限管理 中允许自启动。",
            "Allow auto-start in i Manager → App Management → Permissions.",
            "iマネージャー > アプリ管理 > 権限管理で自動起動を許可してください。"
        ),
        AppStringKey.BATTERY_VIVO_STEP_4 to LocalizedString(
            "在“设置 > 应用 > PixGo > 权限”中允许后台定位。",
            "Allow background location in \"Settings > Apps > PixGo > Permissions\".",
            "「設定 > アプリ > PixGo > 権限」でバックグラウンド位置情報を許可してください。"
        ),
        AppStringKey.BATTERY_VIVO_STEP_5 to LocalizedString(
            "如果系统支持，请在最近任务中锁定 PixGo。",
            "If the system supports it, lock PixGo in recent tasks.",
            "システムがサポートしている場合、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_HUAWEI_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > 应用启动管理”，找到 PixGo。",
            "Open \"Settings > Battery > App Launch Management\" and find PixGo.",
            "「設定 > バッテリー > アプリ起動管理」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_HUAWEI_STEP_2 to LocalizedString(
            "关闭自动管理，并打开所有手动管理开关。",
            "Turn off auto management; enable manual switches.",
            "自動管理をオフにし、すべての手動管理スイッチをオンにしてください。"
        ),
        AppStringKey.BATTERY_HUAWEI_STEP_3 to LocalizedString(
            "确保“自启动、关联启动、后台活动”全部允许。",
            "Ensure \"Auto-start, Associated Launch, Background Activity\" are all allowed.",
            "「自動起動、関連起動、バックグラウンド活動」がすべて許可されていることを確認してください。"
        ),
        AppStringKey.BATTERY_HUAWEI_STEP_4 to LocalizedString(
            "如果系统内有手机管家，也请同步检查相同设置。",
            "If the system has Phone Manager, also check the same settings there.",
            "システムにスマホマネージャーがある場合、同じ設定をそちらでも確認してください。"
        ),
        AppStringKey.BATTERY_HUAWEI_STEP_5 to LocalizedString(
            "如果系统支持，请在最近任务中锁定 PixGo。",
            "If the system supports it, lock PixGo in recent tasks.",
            "システムがサポートしている場合、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_SAMSUNG_STEP_1 to LocalizedString(
            "打开“设置 > 电池和设备维护 > 电池 > 后台使用限制”。",
            "Open \"Settings > Battery and Device Care > Battery > Background Usage Limits\".",
            "「設定 > バッテリーとデバイスケア > バッテリー > バックグラウンド使用制限」を開いてください。"
        ),
        AppStringKey.BATTERY_SAMSUNG_STEP_2 to LocalizedString(
            "把 PixGo 从“休眠应用”和“深度休眠应用”中移除。",
            "Remove PixGo from \"Sleeping Apps\" and \"Deep Sleeping Apps\".",
            "PixGoを「スリープアプリ」と「ディープスリープアプリ」から削除してください。"
        ),
        AppStringKey.BATTERY_SAMSUNG_STEP_3 to LocalizedString(
            "把 PixGo 加入“永不休眠应用”。",
            "Add PixGo to \"Never Sleeping Apps\".",
            "PixGoを「スリープしないアプリ」に追加してください。"
        ),
        AppStringKey.BATTERY_SAMSUNG_STEP_4 to LocalizedString(
            "打开 PixGo 的应用信息 > 电池，并选择“不受限制”。",
            "Open PixGo's App Info > Battery and select \"Unrestricted\".",
            "PixGoのアプリ情報 > バッテリーを開き、「制限なし」を選択してください。"
        ),
        AppStringKey.BATTERY_HONOR_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > 应用启动管理”，找到 PixGo。",
            "Open \"Settings > Battery > App Launch Management\" and find PixGo.",
            "「設定 > バッテリー > アプリ起動管理」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_HONOR_STEP_2 to LocalizedString(
            "关闭自动管理，并打开“自启动、关联启动、后台活动”。",
            "Turn off auto management and enable \"Auto-start, Associated Launch, Background Activity\".",
            "自動管理をオフにし、「自動起動、関連起動、バックグラウンド活動」をオンにしてください。"
        ),
        AppStringKey.BATTERY_HONOR_STEP_3 to LocalizedString(
            "在“设置 > 应用 > PixGo > 电池”中选择“不受限制”。",
            "Select \"Unrestricted\" in \"Settings > Apps > PixGo > Battery\".",
            "「設定 > アプリ > PixGo > バッテリー」で「制限なし」を選択してください。"
        ),
        AppStringKey.BATTERY_HONOR_STEP_4 to LocalizedString(
            "如果有系统管家，请同步允许后台运行和自启动。",
            "If System Manager exists, also allow background run and auto-start.",
            "システムマネージャーがある場合、バックグラウンド実行と自動起動も許可してください。"
        ),
        AppStringKey.BATTERY_HONOR_STEP_5 to LocalizedString(
            "长时间导入时，请在最近任务中锁定 PixGo。",
            "Lock PixGo in recent tasks during long imports.",
            "長時間のインポート中は、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_MEIZU_STEP_1 to LocalizedString(
            "打开“手机管家 > 权限管理 > 后台管理”，找到 PixGo。",
            "Open \"Phone Manager > Permission Management > Background Management\" and find PixGo.",
            "「スマホマネージャー > 権限管理 > バックグラウンド管理」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_MEIZU_STEP_2 to LocalizedString(
            "允许 PixGo 后台运行和自启动。",
            "Allow PixGo background running and auto-start.",
            "PixGoのバックグラウンド実行と自動起動を許可してください。"
        ),
        AppStringKey.BATTERY_MEIZU_STEP_3 to LocalizedString(
            "在“设置 > 电量管理 > 耗电管理”中关闭 PixGo 的智能休眠。",
            "Turn off smart sleep for PixGo in \"Settings > Power Management > Power Consumption Management\".",
            "「設定 > 電力管理 > 消費電力管理」でPixGoのスマートスリープをオフにしてください。"
        ),
        AppStringKey.BATTERY_MEIZU_STEP_4 to LocalizedString(
            "传输期间保持屏幕常亮，避免系统清理后台任务。",
            "Keep screen on during transfer so the system won’t clear background tasks.",
            "転送中は画面を点灯したままにし、システムによるバックグラウンドタスクのクリアを防いでください。"
        ),
        AppStringKey.BATTERY_LENOVO_MOTO_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > 电池优化”，切换到所有应用。",
            "Open \"Settings > Battery > Battery Optimization\" and switch to All Apps.",
            "「設定 > バッテリー > バッテリー最適化」を開き、すべてのアプリに切り替えてください。"
        ),
        AppStringKey.BATTERY_LENOVO_MOTO_STEP_2 to LocalizedString(
            "找到 PixGo，并选择“不优化”或“不受限制”。",
            "Find PixGo and select \"Don't Optimize\" or \"Unrestricted\".",
            "PixGoを見つけ、「最適化しない」または「制限なし」を選択してください。"
        ),
        AppStringKey.BATTERY_LENOVO_MOTO_STEP_3 to LocalizedString(
            "在“应用信息 > 电池”中允许后台使用。",
            "Allow background usage in \"App Info > Battery\".",
            "「アプリ情報 > バッテリー」でバックグラウンド使用を許可してください。"
        ),
        AppStringKey.BATTERY_LENOVO_MOTO_STEP_4 to LocalizedString(
            "如有后台应用管理，请把 PixGo 加入允许列表。",
            "If a background manager exists, allowlist PixGo.",
            "バックグラウンドアプリ管理がある場合、PixGoを許可リストに追加してください。"
        ),
        AppStringKey.BATTERY_PIXEL_STEP_1 to LocalizedString(
            "打开“设置 > 应用 > PixGo > 应用电池用量”。",
            "Open \"Settings > Apps > PixGo > App Battery Usage\".",
            "「設定 > アプリ > PixGo > アプリバッテリー使用量」を開いてください。"
        ),
        AppStringKey.BATTERY_PIXEL_STEP_2 to LocalizedString(
            "选择“不受限制”。",
            "Select \"Unrestricted\".",
            "「制限なし」を選択してください。"
        ),
        AppStringKey.BATTERY_PIXEL_STEP_3 to LocalizedString(
            "关闭针对 PixGo 的暂停应用活动或自动清理限制。",
            "Disable paused-app activity/auto-clear for PixGo.",
            "PixGoのアプリ活動の一時停止または自動クリア制限をオフにしてください。"
        ),
        AppStringKey.BATTERY_PIXEL_STEP_4 to LocalizedString(
            "长时间传输时保持设备充电或关闭省电模式。",
            "Keep charging or disable power saving during long transfers.",
            "長時間の転送中はデバイスを充電するか、省電力モードをオフにしてください。"
        ),
        AppStringKey.BATTERY_SONY_STEP_1 to LocalizedString(
            "打开“设置 > 应用 > PixGo > 电池”。",
            "Open \"Settings > Apps > PixGo > Battery\".",
            "「設定 > アプリ > PixGo > バッテリー」を開いてください。"
        ),
        AppStringKey.BATTERY_SONY_STEP_2 to LocalizedString(
            "选择“不受限制”，并允许后台活动。",
            "Select \"Unrestricted\" and allow background activity.",
            "「制限なし」を選択し、バックグラウンド活動を許可してください。"
        ),
        AppStringKey.BATTERY_SONY_STEP_3 to LocalizedString(
            "关闭针对 PixGo 的 STAMINA 或省电限制。",
            "Disable STAMINA/power-saving limits for PixGo.",
            "PixGoのSTAMINAまたは省電力制限をオフにしてください。"
        ),
        AppStringKey.BATTERY_SONY_STEP_4 to LocalizedString(
            "长时间 USB/FTP 传输时保持亮屏。",
            "Keep the screen on during long USB/FTP transfers.",
            "長時間のUSB/FTP転送中は画面を点灯したままにしてください。"
        ),
        AppStringKey.BATTERY_ASUS_STEP_1 to LocalizedString(
            "打开“设置 > 电池 > PowerMaster”或“电池优化”。",
            "Open \"Settings > Battery > PowerMaster\" or \"Battery Optimization\".",
            "「設定 > バッテリー > PowerMaster」または「バッテリー最適化」を開いてください。"
        ),
        AppStringKey.BATTERY_ASUS_STEP_2 to LocalizedString(
            "将 PixGo 设置为不优化或不受限制。",
            "Set PixGo to not optimized or unrestricted.",
            "PixGoを最適化しないまたは制限なしに設定してください。"
        ),
        AppStringKey.BATTERY_ASUS_STEP_3 to LocalizedString(
            "在自启动管理中允许 PixGo 自启动。",
            "Allow PixGo auto-start in the auto-start management.",
            "自動起動管理でPixGoの自動起動を許可してください。"
        ),
        AppStringKey.BATTERY_ASUS_STEP_4 to LocalizedString(
            "关闭清理后台应用时对 PixGo 的限制。",
            "Don’t restrict PixGo when clearing background apps.",
            "バックグラウンドアプリのクリア時のPixGoへの制限をオフにしてください。"
        ),
        AppStringKey.BATTERY_GENERIC_STEP_1 to LocalizedString(
            "打开“设置 > 电池”，找到 PixGo。",
            "Open \"Settings > Battery\" and find PixGo.",
            "「設定 > バッテリー」を開き、PixGoを見つけてください。"
        ),
        AppStringKey.BATTERY_GENERIC_STEP_2 to LocalizedString(
            "关闭电池优化，或将其设置为“不受限制”。",
            "Turn off battery optimization or set it to \"Unrestricted\".",
            "バッテリー最適化をオフにするか、「制限なし」に設定してください。"
        ),
        AppStringKey.BATTERY_GENERIC_STEP_3 to LocalizedString(
            "允许 PixGo 在后台活动。",
            "Allow PixGo to run in the background.",
            "PixGoのバックグラウンド活動を許可してください。"
        ),
        AppStringKey.BATTERY_GENERIC_STEP_4 to LocalizedString(
            "如果桌面支持，请在最近任务中锁定 PixGo。",
            "If supported, lock PixGo in recent tasks.",
            "ランチャーがサポートしている場合、最近のタスクでPixGoをロックしてください。"
        ),
        AppStringKey.BATTERY_GENERIC_STEP_5 to LocalizedString(
            "长时间传输时，关闭系统激进清理或后台冻结策略。",
            "Disable aggressive cleanup/background freeze during long transfers.",
            "長時間の転送中は、システムの積極的なクリーンアップまたはバックグラウンド凍結ポリシーをオフにしてください。"
        ),
        AppStringKey.FTP_IMPORT_UPLOAD_COMPLETED_BUT_FILE_MISSING to LocalizedString(
            "FTP 上传已完成，但接收文件不存在",
            "FTP upload completed but received file does not exist",
            "FTPアップロード完了、しかし受信ファイルが存在しません"
        ),
        AppStringKey.FTP_IMPORT_FINALIZATION_FAILED to LocalizedString("FTP 导入收尾失败。", "FTP import finalization failed.", "FTPインポートの終了処理に失敗しました。"),
        AppStringKey.FTP_IMPORT_UPLOAD_FINALIZATION_FAILED to LocalizedString("FTP 上传收尾失败", "FTP upload finalization failed", "FTPアップロードの終了処理に失敗しました"),
        AppStringKey.FTP_SETTINGS_SAVED to LocalizedString("FTP 参数已保存。", "FTP settings saved.", "FTP 設定を保存しました。"),
        AppStringKey.FTP_PORT_INVALID to LocalizedString(
            "请输入有效的 FTP 端口（1-65535）。",
            "Please enter a valid FTP port (1-65535).",
            "有効な FTP ポート（1-65535）を入力してください。"
        ),
        AppStringKey.FTP_PORT_RANGE to LocalizedString(
            "FTP 端口必须在 1 到 65535 之间。",
            "FTP port must be between 1 and 65535.",
            "FTP ポートは 1 から 65535 の範囲で指定してください。"
        ),
        AppStringKey.FTP_USERNAME_REQUIRED to LocalizedString("FTP 用户名不能为空。", "FTP username is required.", "FTP ユーザー名は必須です。"),
        AppStringKey.FTP_USERNAME_TOO_LONG to LocalizedString(
            "FTP 用户名不能超过 48 个字符。",
            "FTP username must be 48 characters or fewer.",
            "FTP ユーザー名は 48 文字以内にしてください。"
        ),
        AppStringKey.FTP_USERNAME_INVALID to LocalizedString(
            "FTP 用户名不能包含空格、路径分隔符或控制字符。",
            "FTP username cannot contain spaces, path separators, or control characters.",
            "FTP ユーザー名に空白、パス区切り、制御文字は使えません。"
        ),
        AppStringKey.FTP_SAVE_FAILED to LocalizedString("FTP 配置保存失败。", "Failed to save FTP settings.", "FTP 設定の保存に失敗しました。"),
        AppStringKey.FTP_CREDENTIALS_LOADING to LocalizedString(
            "FTP 凭据仍在加载，请稍候。",
            "FTP credentials are still loading. Please wait.",
            "FTP 認証情報を読み込み中です。しばらくお待ちください。"
        ),
        AppStringKey.FTP_START_FAILED to LocalizedString(
            "FTP 接收服务启动失败，请检查端口是否被占用。",
            "Failed to start FTP receiver. Check if the port is already in use.",
            "FTP 受信サービスを開始できませんでした。ポートが使用中でないか確認してください。"
        ),
        AppStringKey.FTP_SAVE_PATH_DIRECTORY to LocalizedString("FTP 保存位置必须是文件夹。", "FTP save path must be a directory.", "FTP の保存先はフォルダである必要があります。"),
        AppStringKey.FTP_SAVE_PATH_CREATE to LocalizedString("无法创建 FTP 保存位置。", "FTP save path could not be created.", "FTP の保存先を作成できませんでした。"),
        AppStringKey.FTP_SAVE_PATH_WRITABLE to LocalizedString(
            "FTP 保存位置不可写，请更换保存位置或检查权限。",
            "FTP save path is not writable.",
            "FTP の保存先に書き込めません。保存先または権限を確認してください。"
        ),
        AppStringKey.FTP_SAVE_PATH_INVALID to LocalizedString("FTP 保存位置无效：%s", "FTP save path is invalid: %s", "FTP の保存先が無効です：%s"),
        AppStringKey.FTP_SAVE_PATH_INVALID_UNKNOWN_REASON to LocalizedString("未知原因", "unknown reason", "不明な理由"),
        AppStringKey.PHOTO_PREVIEW_LOAD_FAILED to LocalizedString(
            "暂时无法加载这个文件的预览。",
            "Unable to load preview for this file temporarily.",
            "このファイルのプレビューを一時的に読み込めません。"
        ),
        AppStringKey.PHOTO_PREVIEW_LOAD_FAILED_GENERIC to LocalizedString("预览加载失败。", "Preview loading failed.", "プレビューの読み込みに失敗しました。"),
        AppStringKey.TRANSFER_RECOVERY_FAILED to LocalizedString("传输恢复失败。", "Transfer recovery failed.", "転送復旧に失敗しました。"),
        AppStringKey.TROUBLESHOOT_VM_NO_FAILURES_TO_DIAGNOSE to LocalizedString(
            "没有可用于诊断的最近连接失败记录。",
            "No recent connection failures for diagnosis.",
            "最近の接続失敗記録がありません。"
        ),
        AppStringKey.TROUBLESHOOT_VM_RERUNNING_DIAGNOSTICS to LocalizedString("正在重新运行连接诊断...", "Re-running connection diagnostics...", "接続診断を再実行中..."),
        AppStringKey.TROUBLESHOOT_VM_DIAGNOSTICS_COMPLETED to LocalizedString("诊断已完成。", "Diagnostics completed.", "診断が完了しました。"),
        AppStringKey.TROUBLESHOOT_VM_NO_FAILURES_TO_AUTOFIX to LocalizedString(
            "没有可用于自动修复的最近连接失败记录。",
            "No recent connection failures for auto-fix.",
            "自動修正用の最近の接続失敗記録がありません。"
        ),
        AppStringKey.TROUBLESHOOT_VM_FTP_MANUAL_SETUP_REQUIRED to LocalizedString(
            "FTP 接收仍需先在 PixGo 中完成手动设置，然后相机才能重试。",
            "FTP receive still needs manual setup before camera retry.",
            "FTP受信はPixGoで手動設定を完了した後にカメラが再試行できます。"
        ),
        AppStringKey.TROUBLESHOOT_VM_ATTEMPTING_AUTOFIX to LocalizedString("正在尝试自动修复...", "Attempting auto-fix...", "自動修正を試行中..."),
        AppStringKey.TROUBLESHOOT_VM_AUTOFIX_NO_COMPATIBLE_PATH to LocalizedString(
            "自动修复没有找到兼容的相机路径，请按高亮步骤处理后再试。",
            "Auto-fix found no compatible path. Follow the steps and retry.",
            "自動修正で互換性のあるカメラパスが見つかりませんでした。ハイライトされた手順に従って再試行してください。"
        ),
        AppStringKey.TROUBLESHOOT_VM_AUTOFIX_RESTORED to LocalizedString(
            "自动修复已恢复连接，正在返回相机流程。",
            "Auto-fix restored connection. Returning to camera flow.",
            "自動修正で接続が回復しました。カメラフローに戻ります。"
        ),
        AppStringKey.TROUBLESHOOT_VM_AUTOFIX_RAN_MANUAL_CHECK to LocalizedString(
            "自动修复已执行，但当前连接仍需要手动检查。",
            "Auto-fix ran, but connection still needs manual check.",
            "自動修正が実行されましたが、現在の接続はまだ手動確認が必要です。"
        ),
        AppStringKey.TROUBLESHOOT_VM_AUTOFIX_STARTED to LocalizedString(
            "自动修复已启动连接流程，请确认系统弹窗并在需要时再次重试。",
            "Auto-fix started. Confirm system dialogs and retry if needed.",
            "自動修正で接続プロセスが開始されました。システムダイアログを確認し、必要に応じて再試行してください。"
        ),
        AppStringKey.TROUBLESHOOT_VM_MISSING_CAMERA_INFO to LocalizedString(
            "缺少重试连接所需的相机信息。",
            "Missing camera info needed to retry.",
            "接続の再試行に必要なカメラ情報がありません。"
        ),
        AppStringKey.TROUBLESHOOT_VM_RETRYING_CONNECTION to LocalizedString("正在重试连接...", "Retrying connection...", "接続を再試行中..."),
        AppStringKey.TROUBLESHOOT_VM_CONNECTION_RESTORED to LocalizedString(
            "连接已恢复，正在返回相机流程。",
            "Connection restored. Returning to camera flow.",
            "接続が回復しました。カメラフローに戻ります。"
        ),
        AppStringKey.TROUBLESHOOT_VM_CONNECTION_PENDING to LocalizedString(
            "连接状态仍在等待中，请稍后再次重试。",
            "Connection is still pending. Please try again later.",
            "接続状態はまだ保留中です。しばらくしてから再試行してください。"
        ),
        AppStringKey.TROUBLESHOOT_VM_USB_PERMISSION_GRANTED_SHORT to LocalizedString("USB 权限已授予。", "USB permission granted.", "USB権限が付与されました。"),
        AppStringKey.TROUBLESHOOT_VM_USB_CAMERA_REDETECTED to LocalizedString(
            "已再次检测到 USB 相机，现在可以安全重试。",
            "USB camera detected again. It is now safe to retry.",
            "USBカメラが再検出されました。安全に再試行できます。"
        ),
        AppStringKey.TROUBLESHOOT_VM_DIAGNOSIS_READY_TO_RECONNECT to LocalizedString(
            "诊断完成，当前环境已适合再次尝试连接。",
            "Diagnostics complete. Ready to reconnect.",
            "診断完了。環境は接続の再試行に適しています。"
        ),
        AppStringKey.PHOTO_VIEWER_NO_PREVIEWABLE_FILES to LocalizedString("未找到可预览的文件。", "No previewable files found.", "プレビュー可能なファイルが見つかりません。"),
        AppStringKey.PHOTO_VIEWER_DOWNLOAD_STARTED to LocalizedString("已开始下载原图到手机", "Started downloading original to phone", "オリジナルをスマホにダウンロード開始"),
        AppStringKey.PHOTO_VIEWER_DOWNLOAD_CANNOT_START to LocalizedString(
            "无法开始下载，请确认相机仍保持连接。",
            "Cannot start download. Confirm camera is still connected.",
            "ダウンロードを開始できません。カメラが接続されているか確認してください。"
        ),
        AppStringKey.PHOTO_VIEWER_PREPARING_SHARE to LocalizedString("正在准备分享原图...", "Preparing to share original...", "オリジナルの共有準備中..."),
        AppStringKey.PHOTO_VIEWER_CANNOT_PREPARE_SHARE to LocalizedString(
            "无法准备分享原图，请确认相机仍保持连接。",
            "Cannot prepare share. Confirm camera is still connected.",
            "共有の準備ができません。カメラが接続されているか確認してください。"
        ),
        AppStringKey.PHOTO_VIEWER_SHARE_ORIGINAL to LocalizedString("分享原图", "Share Original", "オリジナルを共有"),
        AppStringKey.PHOTO_VIEWER_SHARE_SHEET_OPENED to LocalizedString("已打开系统分享面板", "Share sheet opened", "共有シートが開きました"),
        AppStringKey.PHOTO_VIEWER_SHARE_SHEET_UNAVAILABLE to LocalizedString("无法打开系统分享面板", "Unable to open share sheet", "共有シートを開けません"),
        AppStringKey.PHOTO_VIEWER_DELETING_IMAGES to LocalizedString("正在删除相机中的图像...", "Deleting images from camera...", "カメラ内の画像を削除中..."),
        AppStringKey.PHOTO_VIEWER_CANNOT_DELETE to LocalizedString(
            "无法删除当前图像，请确认相机允许删除并保持连接。",
            "Cannot delete. Confirm camera allows deletion and stays connected.",
            "画像を削除できません。カメラが削除を許可し、接続を維持しているか確認してください。"
        ),
        AppStringKey.PHOTO_VIEWER_UNABLE_TO_DELETE to LocalizedString("无法删除当前图像。", "Unable to delete image.", "画像を削除できません。"),
        AppStringKey.PHOTO_VIEWER_IMAGES_DELETED to LocalizedString("已删除相机中的图像", "Images deleted from camera", "カメラ内の画像が削除されました"),
        AppStringKey.PHOTO_VIEWER_OOM_PREVIEW to LocalizedString("内存不足，无法加载预览。", "Out of memory, unable to load preview.", "メモリ不足によりプレビューを読み込めません。"),
        AppStringKey.SETTINGS_FEEDBACK_BODY_PROMPT to LocalizedString(
            "请描述您遇到的问题、建议或希望优化的地方：",
            "Describe the issue, suggestion, or improvement:",
            "遭遇した問題、提案、または改善したい点を記述してください："
        ),
        AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_GENERATED to LocalizedString("已生成日志 ZIP：", "Log ZIP generated: ", "ログZIPを生成しました: "),
        AppStringKey.SETTINGS_FEEDBACK_ATTACH_ZIP to LocalizedString(
            "提交反馈时请一并上传这个 ZIP 文件。",
            "Attach the generated ZIP when submitting.",
            "フィードバック送信時に、このZIPファイルも添付してください。"
        ),
        AppStringKey.SETTINGS_FEEDBACK_TITLE to LocalizedString("PixGo 反馈", "PixGo Feedback", "PixGo フィードバック"),
        AppStringKey.SETTINGS_FEEDBACK_PROJECT_URL_LABEL to LocalizedString("项目地址:", "Project URL:", "プロジェクトURL:"),
        AppStringKey.SETTINGS_DEFAULT_RELEASE_NOTES to LocalizedString(
            "优化了产品体验，修复了已知问题。",
            "Improved product experience and fixed known issues.",
            "製品エクスペリエンスを改善し、既知の問題を修正しました。"
        ),
        AppStringKey.SETTINGS_SHARE_FEEDBACK_LOGS to LocalizedString("分享反馈日志", "Share Feedback Logs", "フィードバックログを共有"),
        AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_TITLE to LocalizedString("PixGo 反馈日志 ZIP", "PixGo feedback log ZIP", "PixGo フィードバックログZIP"),
        AppStringKey.SETTINGS_FEEDBACK_LOG_ZIP_WITH_NAME to LocalizedString("PixGo 反馈日志 ZIP：%s", "PixGo feedback log ZIP: %s", "PixGo フィードバックログZIP: %s"),
        AppStringKey.SETTINGS_SHARE_OR_SAVE_LOG_ZIP to LocalizedString("分享或保存日志 ZIP", "Share or save log ZIP", "ログZIPを共有または保存"),
        AppStringKey.SETTINGS_RUNTIME_LOG_FEEDBACK_SUBJECT to LocalizedString("PixGo 运行日志反馈", "PixGo Runtime Log Feedback", "PixGo 実行ログフィードバック"),
        AppStringKey.TRANSFER_VM_UNABLE_TO_START to LocalizedString("无法启动传输任务。", "Unable to start transfer task.", "転送タスクを開始できません。"),
        AppStringKey.HOME_CAMERA_SCAN_FAILED to LocalizedString(
            "扫描相机失败，请检查 USB 连接后重试。",
            "Camera scan failed. Check USB and retry.",
            "カメラスキャンに失敗しました。USB接続を確認してリトライしてください。"
        ),
        AppStringKey.HOME_CONNECT_CAMERA_FAILED to LocalizedString("连接相机失败，请重试。", "Failed to connect to camera. Please retry.", "カメラへの接続に失敗しました。リトライしてください。"),
        AppStringKey.HOME_USB_CONNECT_FAILED to LocalizedString(
            "USB 连接失败，请检查相机已开机并解锁屏幕后重试。",
            "USB failed. Power on/unlock the camera, then retry.",
            "USB接続に失敗しました。カメラの電源がオンでロック解除されていることを確認してからリトライしてください。"
        ),
        AppStringKey.HOME_USB_CONNECTION_TIMEOUT to LocalizedString(
            "USB 连接超时，请检查数据线是否正确连接，并在弹出授权时点击允许。",
            "USB timed out. Check the data cable and tap Allow when prompted.",
            "USB接続がタイムアウトしました。ケーブルの接続を確認し、許可ダイアログが出たらタップしてください。"
        ),
        AppStringKey.HOME_FTP_CONNECTION_TIMEOUT to LocalizedString("FTP 连接超时。", "FTP connection timed out.", "FTP接続がタイムアウトしました。"),
        AppStringKey.VIEW_MODE_GRID to LocalizedString("网格", "Grid", "グリッド"),
        AppStringKey.VIEW_MODE_LIST to LocalizedString("列表", "List", "リスト"),
        AppStringKey.VIEW_MODE_WATERFALL to LocalizedString("瀑布流", "Waterfall", "ウォーターフォール"),
        AppStringKey.SORT_BY_TIME to LocalizedString("时间线", "Timeline", "タイムライン"),
        AppStringKey.SORT_BY_SIZE to LocalizedString("大小", "Size", "サイズ"),
        AppStringKey.SORT_BY_NAME to LocalizedString("名称", "Name", "名前")
    )

    fun resolve(language: AppLanguage, key: AppStringKey, vararg args: Any): String {
        val pattern = all.getValue(key).resolve(language)
        if (args.isEmpty()) return pattern
        return String.format(Locale.ROOT, pattern, *args)
    }
}
