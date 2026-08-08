package com.pixgo.app.core.transfer

import java.util.Locale

internal data class FtpCameraTransferTotalHint(
    val totalFiles: Int,
    val source: String
)

internal object FtpCameraTransferTotalParser {
    private const val MAX_CAMERA_TOTAL_FILES = 100_000
    private const val MAX_DIAGNOSTIC_TEXT_LENGTH = 120

    private val blockedCommands = setOf(
        "ABOR",
        "ACCT",
        "ALLO",
        "APPE",
        "CDUP",
        "CWD",
        "DELE",
        "EPRT",
        "EPSV",
        "FEAT",
        "LIST",
        "MDTM",
        "MKD",
        "MLSD",
        "MLST",
        "MODE",
        "NLST",
        "NOOP",
        "PASS",
        "PASV",
        "PORT",
        "PWD",
        "QUIT",
        "REST",
        "RETR",
        "RMD",
        "RNFR",
        "RNTO",
        "SIZE",
        "STOR",
        "STOU",
        "STRU",
        "SYST",
        "TYPE",
        "USER"
    )

    private val metadataCommands = setOf(
        "CLNT",
        "HELP",
        "HOST",
        "OPTS",
        "SITE",
        "STAT"
    )

    private val explicitCommands = setOf(
        "COUNT",
        "FILECOUNT",
        "FILE_COUNT",
        "FILES_TOTAL",
        "IMAGECOUNT",
        "IMAGE_COUNT",
        "ITEMCOUNT",
        "ITEM_COUNT",
        "NUMFILES",
        "NUM_FILES",
        "OBJECTCOUNT",
        "OBJECT_COUNT",
        "PHOTOCOUNT",
        "PHOTO_COUNT",
        "QUEUE_TOTAL",
        "SELECTEDCOUNT",
        "SELECTED_COUNT",
        "SENDCOUNT",
        "SEND_COUNT",
        "SEND_NUM",
        "SEND_TOTAL",
        "TOTAL",
        "TOTALFILES",
        "TOTAL_FILES",
        "TRANSFERCOUNT",
        "TRANSFER_COUNT",
        "TRANSFER_TOTAL",
        "XFERCOUNT",
        "XFER_COUNT",
        "XFER_TOTAL"
    )

    private val totalKeywordPattern = Regex(
        pattern = "(TOTAL|TOTAL[_ -]?(FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?|CONTENTS?|COUNT|NUM)|" +
            "(FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)[_ -]?TOTAL|" +
            "(FILE|PHOTO|IMAGE|ITEM|OBJECT|CONTENT|SELECTED|QUEUE|SEND|TRANSFER|XFER)[_ -]?(COUNT|NUM|NUMBER|TOTAL)|" +
            "(COUNT|NUM|NUMBER)[_ -]?(FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)|" +
            "NUM[_ -]?OF[_ -]?(FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?))",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val cameraQueueContextPattern = Regex(
        pattern = "(FILE|PHOTO|IMAGE|ITEM|OBJECT|CONTENT|SELECTED|QUEUE|SEND|TRANSFER|XFER)",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val byteOrSizePattern = Regex(
        pattern = "(BYTE|BYTES|SIZE|LENGTH|ALLOC|ALLO)",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val labeledCountPatterns = listOf(
        Regex(
            pattern = "(?:TOTAL|TOTAL[_ -]?(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?|CONTENTS?|COUNT|NUM)|" +
                "(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)[_ -]?TOTAL|" +
                "(?:FILE|PHOTO|IMAGE|ITEM|OBJECT|CONTENT|SELECTED|QUEUE|SEND|TRANSFER|XFER)[_ -]?(?:COUNT|NUM|NUMBER|TOTAL)|" +
                "(?:COUNT|NUM|NUMBER)[_ -]?(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)|" +
                "NUM[_ -]?OF[_ -]?(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)|" +
                "COUNT|NUM|NUMBER)" +
                "\\s*[\"']?\\s*[:=]\\s*(\\d{1,6})",
            options = setOf(RegexOption.IGNORE_CASE)
        ),
        Regex(
            pattern = "(?:TOTAL|COUNT|NUM|NUMBER)\\s+(\\d{1,6})\\b",
            options = setOf(RegexOption.IGNORE_CASE)
        ),
        Regex(
            pattern = "(\\d{1,6})\\s*(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)\\s*(?:TOTAL|SELECTED|QUEUED|TO[_ -]?SEND)",
            options = setOf(RegexOption.IGNORE_CASE)
        ),
        Regex(
            pattern = "(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?|SELECTED|QUEUE|SEND|TRANSFER|XFER)" +
                "[^\\d]{0,24}\\d{1,6}\\s*(?:/|OF)\\s*(\\d{1,6})",
            options = setOf(RegexOption.IGNORE_CASE)
        ),
        Regex(
            pattern = "\\d{1,6}\\s*(?:/|OF)\\s*(\\d{1,6})" +
                "[^A-Z0-9]{0,12}(?:FILES?|PHOTOS?|IMAGES?|ITEMS?|OBJECTS?)",
            options = setOf(RegexOption.IGNORE_CASE)
        )
    )

    fun parse(command: String?, argument: String?, requestLine: String?): FtpCameraTransferTotalHint? {
        val normalizedCommand = command.orEmpty().trim().uppercase(Locale.US)
        if (normalizedCommand.isBlank() || normalizedCommand in blockedCommands) {
            return null
        }

        val normalizedArgument = argument.orEmpty().trim()
        val normalizedRequestLine = requestLine.orEmpty().trim()
        val searchableText = listOf(normalizedCommand, normalizedArgument, normalizedRequestLine)
            .filter { it.isNotBlank() }
            .joinToString(separator = " ")

        val commandLooksExplicit = normalizedCommand in explicitCommands ||
            normalizedCommand.startsWith("X") && totalKeywordPattern.containsMatchIn(searchableText)
        val metadataCommandWithTotal = normalizedCommand in metadataCommands &&
            (
                totalKeywordPattern.containsMatchIn(searchableText) ||
                    Regex("\\b(?:COUNT|NUM|NUMBER)\\s*[:=]\\s*\\d{1,6}\\b", RegexOption.IGNORE_CASE)
                        .containsMatchIn(searchableText) ||
                    cameraQueueContextPattern.containsMatchIn(searchableText) &&
                    Regex("\\d{1,6}\\s*(?:/|OF)\\s*\\d{1,6}", RegexOption.IGNORE_CASE)
                        .containsMatchIn(searchableText)
                )

        if (!commandLooksExplicit && !metadataCommandWithTotal) {
            return null
        }

        if (byteOrSizePattern.containsMatchIn(searchableText) &&
            !cameraQueueContextPattern.containsMatchIn(searchableText)
        ) {
            return null
        }

        val total = labeledCountPatterns
            .asSequence()
            .mapNotNull { pattern ->
                pattern.find(searchableText)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
            }
            .firstOrNull { it in 1..MAX_CAMERA_TOTAL_FILES }
            ?: parseSingleExplicitArgument(normalizedArgument, commandLooksExplicit)
            ?: return null

        return FtpCameraTransferTotalHint(
            totalFiles = total,
            source = normalizedCommand
        )
    }

    fun diagnosticSummary(command: String?, argument: String?, requestLine: String?): String? {
        val normalizedCommand = command.orEmpty().trim().uppercase(Locale.US)
        if (normalizedCommand.isBlank() || normalizedCommand in blockedCommands) {
            return null
        }
        val rawText = listOfNotNull(
            argument?.takeIf { it.isNotBlank() },
            requestLine?.takeIf { it.isNotBlank() }
        ).joinToString(separator = " ")
        val shouldInspect = normalizedCommand in metadataCommands ||
            normalizedCommand.startsWith("X") ||
            totalKeywordPattern.containsMatchIn(rawText) ||
            cameraQueueContextPattern.containsMatchIn(rawText)
        if (!shouldInspect) {
            return null
        }

        val numbers = Regex("\\d{1,6}")
            .findAll(rawText)
            .map { it.value }
            .take(6)
            .joinToString(prefix = "[", postfix = "]")
        val keywords = Regex(
            "(TOTAL|COUNT|NUM|NUMBER|FILE|PHOTO|IMAGE|ITEM|OBJECT|CONTENT|SELECTED|QUEUE|SEND|TRANSFER|XFER|BYTE|SIZE)",
            RegexOption.IGNORE_CASE
        ).findAll(rawText)
            .map { it.value.uppercase(Locale.US) }
            .distinct()
            .take(8)
            .joinToString(prefix = "[", postfix = "]")
        val preview = rawText
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+"), "<email>")
            .replace(Regex("\\d"), "#")
            .take(MAX_DIAGNOSTIC_TEXT_LENGTH)

        return "cmd=$normalizedCommand numbers=$numbers keywords=$keywords preview=$preview"
    }

    private fun parseSingleExplicitArgument(argument: String, commandLooksExplicit: Boolean): Int? {
        if (!commandLooksExplicit) return null
        return argument
            .takeIf { it.matches(Regex("\\d{1,6}")) }
            ?.toIntOrNull()
            ?.takeIf { it in 1..MAX_CAMERA_TOTAL_FILES }
    }
}
