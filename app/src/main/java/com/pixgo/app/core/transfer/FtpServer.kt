package com.pixgo.app.core.transfer

import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.logging.maskForLog
import com.pixgo.app.core.security.FtpCredentials
import org.apache.ftpserver.ConnectionConfigFactory
import org.apache.ftpserver.DataConnectionConfigurationFactory
import org.apache.ftpserver.FtpServerFactory
import org.apache.ftpserver.filesystem.nativefs.impl.NativeFtpFile
import org.apache.ftpserver.ftplet.Authority
import org.apache.ftpserver.ftplet.DefaultFtplet
import org.apache.ftpserver.ftplet.FtpRequest
import org.apache.ftpserver.ftplet.FtpSession
import org.apache.ftpserver.ftplet.Ftplet
import org.apache.ftpserver.ftplet.FtpletResult
import org.apache.ftpserver.listener.ListenerFactory
import org.apache.ftpserver.usermanager.impl.BaseUser
import org.apache.ftpserver.usermanager.impl.ConcurrentLoginPermission
import org.apache.ftpserver.usermanager.impl.WritePermission
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FtpServer(
    private val passivePorts: String = DEFAULT_PASSIVE_PORTS,
    private val saveDir: File,
    private val appLogger: AppLogger,
    private val onUploadStarted: ((localFile: File?, remotePath: String, clientAddress: String) -> Unit)? = null,
    private val onUploadProgress: ((localFile: File?, remotePath: String, clientAddress: String, bytesReceived: Long) -> Unit)? = null,
    private val onUploadCompleted: ((localFile: File, remotePath: String, clientAddress: String) -> Unit)? = null,
    private val onCameraTransferTotalDetected: ((totalFiles: Int, source: String, clientAddress: String) -> Unit)? = null
) {

    private var server: org.apache.ftpserver.FtpServer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val uploadTrackerJobs = linkedMapOf<String, Job>()



    fun start(credentials: FtpCredentials): Boolean {
        return try {
            if (!saveDir.exists()) saveDir.mkdirs()

            val serverFactory = FtpServerFactory()
            serverFactory.connectionConfig = ConnectionConfigFactory().apply {
                isAnonymousLoginEnabled = false
                maxAnonymousLogins = 0
                maxLogins = DEFAULT_MAX_LOGINS
                maxThreads = DEFAULT_MAX_THREADS
                maxLoginFailures = DEFAULT_MAX_LOGIN_FAILURES
                loginFailureDelay = LOGIN_FAILURE_DELAY_MS
            }.createConnectionConfig()

            val listenerFactory = ListenerFactory()
            listenerFactory.port = credentials.port
            listenerFactory.idleTimeout = 0
            listenerFactory.dataConnectionConfiguration = DataConnectionConfigurationFactory().apply {
                passivePorts = this@FtpServer.passivePorts
                idleTime = DATA_IDLE_TIMEOUT_SECONDS
                isActiveEnabled = false
                isPassiveIpCheck = false
            }.createDataConnectionConfiguration()
            serverFactory.addListener("default", listenerFactory.createListener())
            serverFactory.setFtplets(
                mapOf(
                    "pixgo-upload-listener" to createUploadFtplet()
                )
            )

            val user = BaseUser()
            user.name = credentials.username
            user.password = credentials.password
            user.homeDirectory = saveDir.absolutePath
            user.maxIdleTime = DATA_IDLE_TIMEOUT_SECONDS
            user.authorities = listOf<Authority>(
                WritePermission(),
                ConcurrentLoginPermission(DEFAULT_MAX_LOGINS, DEFAULT_MAX_LOGINS_PER_IP)
            )
            serverFactory.userManager.save(user)


            server = serverFactory.createServer()
            server?.start()

            appLogger.info("FtpServer", "FTP server started on port ${credentials.port}, user: ${credentials.username.maskForLog()}")
            true
        } catch (e: Exception) {
            appLogger.error("FtpServer", "Failed to start FTP server: ${e.message}")
            false
        }
    }

    fun stop() {
        val runningServer = server ?: return
        server = null
        clearUploadTrackers()

        runCatching { runningServer.stop() }
            .onSuccess {
                appLogger.debug("FtpServer", "FTP server stopped")
            }
            .onFailure { error ->
                val alreadyStopped = runCatching { runningServer.isStopped }.getOrDefault(false)
                if (alreadyStopped || error.message.isNullOrBlank()) {
                    appLogger.warning(
                        "FtpServer",
                        "FTP server stop completed with an internal warning: ${error.javaClass.simpleName}"
                    )
                } else {
                    appLogger.error("FtpServer", "Failed to stop FTP server: ${error.message}")
                }
            }
    }

    fun getReceivedFiles(): List<File> {
        return listReceivedFiles(saveDir)
    }

    private fun createUploadFtplet(): Ftplet {
        return object : DefaultFtplet() {
            override fun beforeCommand(session: FtpSession, request: FtpRequest): FtpletResult {
                observeCameraTransferTotal(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onUploadStart(session: FtpSession, request: FtpRequest): FtpletResult {
                startUploadTracking(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onUploadUniqueStart(session: FtpSession, request: FtpRequest): FtpletResult {
                startUploadTracking(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onUploadEnd(session: FtpSession, request: FtpRequest): FtpletResult {
                stopUploadTracking(session, request)
                notifyUploadCompleted(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onUploadUniqueEnd(session: FtpSession, request: FtpRequest): FtpletResult {
                stopUploadTracking(session, request)
                notifyUploadCompleted(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onAppendStart(session: FtpSession, request: FtpRequest): FtpletResult {
                startUploadTracking(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onAppendEnd(session: FtpSession, request: FtpRequest): FtpletResult {
                stopUploadTracking(session, request)
                notifyUploadCompleted(session, request)
                return FtpletResult.DEFAULT
            }

            override fun onRenameEnd(session: FtpSession, request: FtpRequest): FtpletResult {
                notifyUploadCompleted(session, request)
                return FtpletResult.DEFAULT
            }
        }
    }

    private fun observeCameraTransferTotal(session: FtpSession, request: FtpRequest) {
        val clientAddress = resolveClientAddress(session)
        val hint = FtpCameraTransferTotalParser.parse(
            command = request.command,
            argument = request.argument,
            requestLine = request.requestLine
        )
        if (hint == null) {
            FtpCameraTransferTotalParser.diagnosticSummary(
                command = request.command,
                argument = request.argument,
                requestLine = request.requestLine
            )?.let { summary ->
                appLogger.debug(
                    "FtpServer",
                    "Camera transfer total probe from $clientAddress: $summary"
                )
            }
            return
        }
        appLogger.info(
            "FtpServer",
            "Detected camera transfer total ${hint.totalFiles} via ${hint.source} from $clientAddress"
        )
        onCameraTransferTotalDetected?.invoke(hint.totalFiles, hint.source, clientAddress)
    }

    private fun startUploadTracking(session: FtpSession, request: FtpRequest) {
        val remotePath = request.argument.orEmpty()
        val clientAddress = resolveClientAddress(session)
        val trackerKey = buildTrackerKey(remotePath, clientAddress)

        synchronized(uploadTrackerJobs) {
            uploadTrackerJobs.remove(trackerKey)?.cancel()
            uploadTrackerJobs[trackerKey] = scope.launch {
                var lastBytes = Long.MIN_VALUE
                var lastNotifyAt = 0L
                var stalledPolls = 0
                var activeFile = resolveActiveUploadFile(session, remotePath, null)
                onUploadStarted?.invoke(activeFile, remotePath, clientAddress)
                while (isActive) {
                    // Re-resolve only when file is missing or bytes have stalled beyond heartbeat window;
                    // this avoids expensive saveDir.walkTopDown() on every 250ms poll.
                    val needsResolve = activeFile == null ||
                        !activeFile.exists() ||
                        (lastBytes != Long.MIN_VALUE && currentBytesOf(activeFile) == lastBytes &&
                            stalledPolls * PROGRESS_POLL_INTERVAL_MS >= PROGRESS_HEARTBEAT_INTERVAL_MS)
                    if (needsResolve) {
                        activeFile = resolveActiveUploadFile(session, remotePath, activeFile)
                        stalledPolls = 0
                    } else {
                        stalledPolls++
                    }
                    val currentBytes = currentBytesOf(activeFile)
                    val shouldSendHeartbeat = lastBytes != Long.MIN_VALUE &&
                        System.currentTimeMillis() - lastNotifyAt >= PROGRESS_HEARTBEAT_INTERVAL_MS
                    if (currentBytes != lastBytes || shouldSendHeartbeat) {
                        onUploadProgress?.invoke(activeFile, remotePath, clientAddress, currentBytes)
                        lastBytes = currentBytes
                        lastNotifyAt = System.currentTimeMillis()
                    }
                    delay(PROGRESS_POLL_INTERVAL_MS)
                }
            }
        }
    }

    private fun stopUploadTracking(session: FtpSession, request: FtpRequest) {
        val trackerKey = buildTrackerKey(request.argument.orEmpty(), resolveClientAddress(session))
        synchronized(uploadTrackerJobs) {
            uploadTrackerJobs.remove(trackerKey)?.cancel()
        }
    }

    private fun notifyUploadCompleted(session: FtpSession, request: FtpRequest) {
        val remotePath = request.argument.orEmpty()
        val uploadedFile = resolveUploadedFile(session, remotePath) ?: run {
            appLogger.warning(
                "FtpServer",
                "Upload ended but the physical file could not be resolved for $remotePath. Check the FTP target folder and shared storage access."
            )
            return
        }

        onUploadProgress?.invoke(uploadedFile, remotePath, resolveClientAddress(session), uploadedFile.length())
        onUploadCompleted?.invoke(uploadedFile, remotePath, resolveClientAddress(session))
    }

    private fun resolveUploadedFile(session: FtpSession, remotePath: String): File? {
        resolveSessionMappedFile(session, remotePath)?.let { mappedFile ->
            if (mappedFile.exists() && mappedFile.isFile) {
                return mappedFile
            }
        }

        val fileName = remotePath
            .trim()
            .replace('\\', '/')
            .substringAfterLast('/')
            .ifBlank { return null }

        findRecentUploadedFile(fileName)?.let { return it }
        return resolveRelativeUploadedFile(remotePath)
    }

    private fun resolveSessionMappedFile(session: FtpSession, remotePath: String): File? {
        val ftpFile = runCatching { session.fileSystemView.getFile(remotePath) }.getOrNull() ?: return null
        return when (val physicalFile = ftpFile.physicalFile) {
            is File -> physicalFile
            is String -> File(physicalFile)
            else -> (ftpFile as? NativeFtpFile)?.physicalFile
        }
    }

    private fun findRecentUploadedFile(fileName: String): File? {
        val cutoff = System.currentTimeMillis() - RECENT_UPLOAD_LOOKBACK_MS
        return saveDir.walkTopDown()
            .filter { it.isFile && it.name == fileName && it.lastModified() >= cutoff }
            .maxByOrNull { it.lastModified() }
    }

    private fun resolveRelativeUploadedFile(remotePath: String): File? {
        val normalizedRelativePath = remotePath
            .trim()
            .replace('\\', '/')
            .trimStart('/')
        if (normalizedRelativePath.isBlank()) {
            return null
        }

        val canonicalSaveDir = runCatching { saveDir.canonicalFile }.getOrElse { saveDir.absoluteFile }
        val candidate = File(canonicalSaveDir, normalizedRelativePath)
        if (isTransientUploadFile(candidate.name)) {
            return null
        }
        val canonicalCandidate = runCatching { candidate.canonicalFile }.getOrElse { candidate.absoluteFile }
        val canonicalSavePath = canonicalSaveDir.path
        val canonicalCandidatePath = canonicalCandidate.path
        val isInsideSaveDir = canonicalCandidatePath == canonicalSavePath ||
            canonicalCandidatePath.startsWith("$canonicalSavePath${File.separator}")

        return canonicalCandidate.takeIf { isInsideSaveDir && it.exists() && it.isFile }
    }

    private fun resolveExpectedUploadFile(remotePath: String): File? {
        val normalizedRelativePath = remotePath
            .trim()
            .replace('\\', '/')
            .trimStart('/')
        if (normalizedRelativePath.isBlank()) {
            return null
        }
        return File(saveDir, normalizedRelativePath)
    }

    private fun resolveActiveUploadFile(
        session: FtpSession,
        remotePath: String,
        previousFile: File?
    ): File? {
        return findActiveUploadFile(
            saveDir = saveDir,
            remotePath = remotePath,
            extraCandidates = listOf(
                previousFile,
                resolveSessionMappedFile(session, remotePath),
                resolveExpectedUploadFile(remotePath)
            )
        )
    }

    private fun buildTrackerKey(remotePath: String, clientAddress: String): String {
        return "${clientAddress.ifBlank { "unknown" }}::$remotePath"
    }

    private fun clearUploadTrackers() {
        synchronized(uploadTrackerJobs) {
            uploadTrackerJobs.values.forEach(Job::cancel)
            uploadTrackerJobs.clear()
        }
    }

    private fun currentBytesOf(file: File?): Long {
        return file?.takeIf(File::exists)?.length() ?: 0L
    }

    companion object {
        const val DEFAULT_PASSIVE_PORTS = "42000-42031"
        const val DEFAULT_MAX_LOGINS = 6
        const val DEFAULT_MAX_LOGINS_PER_IP = 4
        const val DEFAULT_MAX_THREADS = 8
        const val DATA_IDLE_TIMEOUT_SECONDS = 300
        private const val DEFAULT_MAX_LOGIN_FAILURES = 3
        private const val LOGIN_FAILURE_DELAY_MS = 250
        private const val RECENT_UPLOAD_LOOKBACK_MS = 30_000L
        private const val PROGRESS_POLL_INTERVAL_MS = 250L
        private const val PROGRESS_HEARTBEAT_INTERVAL_MS = 1_000L



        val supportedExtensions = setOf(

            "jpg", "jpeg", "png", "gif", "bmp", "webp", "tif", "tiff", "heif", "heic",


            "arw", "arq", "raw", "dng",
            "cr2", "cr3", "crw",
            "nef", "nrw",
            "srf", "sr2",
            "raf",
            "orf",
            "rw2",
            "pef",
            "rwl",
            "x3f",
            "3fr", "fff",
            "iiq",
            "mrw",


            "srw",
            "erf",
            "kdc", "dcr",
            "mef", "mos",
            "r3d",
            "ori",


            "mp4", "m4v", "mov", "mxf", "lrf", "lrv", "avi", "mkv", "webm", "3gp", "3g2",
            "flv", "wmv", "ts", "mts", "m2ts", "m2t", "vob", "mpg", "mpeg", "mpv", "m1v", "m2v",
            "asf", "divx", "f4v", "ogv", "rm", "rmvb", "mod", "tod", "insv", "insp", "mp", "mpe",
            "mpeg4", "qt", "dv", "hdv", "braw"
        )

        fun listReceivedFiles(saveDir: File): List<File> {
            if (!saveDir.exists()) return emptyList()
            return saveDir.walkTopDown()
                .maxDepth(RECEIVED_FILE_SCAN_MAX_DEPTH)
                .filter { it.isFile }
                .filter { it.extension.lowercase() in supportedExtensions }
                .filterNot { isTransientUploadFile(it.name) }
                .sortedByDescending { it.lastModified() }
                .toList()
        }

        fun isTransientUploadFile(fileName: String): Boolean {
            val normalized = fileName.lowercase()
            return normalized.endsWith(".tmp") ||
                normalized.endsWith(".part") ||
                normalized.endsWith(".upload") ||
                normalized.startsWith(".")
        }

        internal fun findActiveUploadFile(
            saveDir: File,
            remotePath: String,
            extraCandidates: List<File?> = emptyList(),
            nowMillis: Long = System.currentTimeMillis()
        ): File? {
            val canonicalSaveDir = runCatching { saveDir.canonicalFile }
                .getOrElse { saveDir.absoluteFile }
            val remoteFileName = remotePath
                .trim()
                .replace('\\', '/')
                .substringAfterLast('/')
                .trim()
            val remoteStem = remoteFileName.substringBeforeLast('.', remoteFileName)
            val recentCutoff = nowMillis - RECENT_UPLOAD_LOOKBACK_MS

            val explicitCandidates = extraCandidates.mapNotNull { candidate ->
                candidate?.canonicalInside(canonicalSaveDir)
                    ?.takeIf { it.lastModified() >= recentCutoff || isTransientUploadFile(it.name) }
            }

            val scannedCandidates = if (saveDir.exists()) {
                saveDir.walkTopDown()
                    .maxDepth(RECEIVED_FILE_SCAN_MAX_DEPTH)
                    .filter { candidate ->
                        candidate.isFile &&
                            candidate.lastModified() >= recentCutoff &&
                            candidate.isLikelyUploadCandidate(remoteFileName, remoteStem)
                    }
                    .mapNotNull { candidate -> candidate.canonicalInside(canonicalSaveDir) }
                    .toList()
            } else {
                emptyList()
            }

            return (explicitCandidates + scannedCandidates)
                .asSequence()
                .filter { it.exists() && it.isFile }
                .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
                .maxWithOrNull(
                    compareBy<File> { candidate ->
                        candidate.activeUploadCandidateScore(remoteFileName, remoteStem)
                    }.thenBy { candidate -> candidate.length() }
                        .thenBy { candidate -> candidate.lastModified() }
                )
        }

        private const val RECEIVED_FILE_SCAN_MAX_DEPTH = 4
    }
}

private fun File.canonicalInside(canonicalSaveDir: File): File? {
    val canonicalCandidate = runCatching { canonicalFile }.getOrElse { absoluteFile }
    val savePath = canonicalSaveDir.path
    val candidatePath = canonicalCandidate.path
    val isInsideSaveDir = candidatePath == savePath ||
        candidatePath.startsWith("$savePath${File.separator}")
    return canonicalCandidate.takeIf { isInsideSaveDir }
}

private fun File.isLikelyUploadCandidate(remoteFileName: String, remoteStem: String): Boolean {
    if (remoteFileName.isBlank()) {
        return FtpServer.isTransientUploadFile(name)
    }

    val normalizedName = name.lowercase()
    val normalizedRemoteName = remoteFileName.lowercase()
    val normalizedStem = remoteStem.lowercase()

    return normalizedName == normalizedRemoteName ||
        normalizedName.contains(normalizedRemoteName) ||
        normalizedStem.length >= 3 && normalizedName.contains(normalizedStem) ||
        FtpServer.isTransientUploadFile(name)
}

private fun File.activeUploadCandidateScore(remoteFileName: String, remoteStem: String): Int {
    val normalizedName = name.lowercase()
    val normalizedRemoteName = remoteFileName.lowercase()
    val normalizedStem = remoteStem.lowercase()
    val hasBytes = length() > 0L
    val isTransient = FtpServer.isTransientUploadFile(name)

    return when {
        normalizedRemoteName.isNotBlank() && normalizedName == normalizedRemoteName && hasBytes -> 50
        normalizedStem.length >= 3 && normalizedName.contains(normalizedStem) && hasBytes -> 45
        isTransient && hasBytes -> 40
        normalizedRemoteName.isNotBlank() && normalizedName == normalizedRemoteName -> 30
        normalizedStem.length >= 3 && normalizedName.contains(normalizedStem) -> 20
        isTransient -> 10
        else -> 0
    }
}

private fun resolveClientAddress(session: FtpSession): String {
    val clientAddress = session.clientAddress
    return clientAddress.address?.hostAddress.orEmpty().ifBlank {
        clientAddress.hostString.orEmpty()
    }
}
