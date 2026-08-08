package com.pixgo.app.core.connection

fun ConnectionType?.toStorageValue(): String {
    return when (this) {
        ConnectionType.USB -> "USB"
        ConnectionType.FTP -> "FTP"
        null -> ""
    }
}

fun String.toConnectionTypeOrNull(): ConnectionType? {
    return when (trim().uppercase()) {
        "USB" -> ConnectionType.USB
        "FTP" -> ConnectionType.FTP
        else -> null
    }
}
