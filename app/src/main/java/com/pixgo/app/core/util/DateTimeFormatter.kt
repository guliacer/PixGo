package com.pixgo.app.core.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun createFormatter(pattern: String, locale: Locale = Locale.getDefault()): SimpleDateFormat =
    SimpleDateFormat(pattern, locale)

fun Long.toDateText(pattern: String = "yyyy-MM-dd", locale: Locale = Locale.getDefault()): String =
    createFormatter(pattern, locale).format(Date(this))

fun Long.toDateTimeText(pattern: String = "yyyy-MM-dd HH:mm", locale: Locale = Locale.getDefault()): String =
    createFormatter(pattern, locale).format(Date(this))

fun Long.toFullDateTimeText(pattern: String = "yyyy-MM-dd HH:mm:ss", locale: Locale = Locale.getDefault()): String =
    createFormatter(pattern, locale).format(Date(this))

fun formatDate(timestamp: Long, pattern: String, locale: Locale = Locale.getDefault()): String =
    createFormatter(pattern, locale).format(Date(timestamp))
