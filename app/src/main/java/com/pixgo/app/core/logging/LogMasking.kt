package com.pixgo.app.core.logging

internal fun String.maskForLog(): String {
    return when {
        isBlank() -> "<blank>"
        length <= 2 -> "${first()}*"
        else -> "${first()}***${last()}"
    }
}

internal fun String.maskPassword(): String = if (isBlank()) "<blank>" else "******"
