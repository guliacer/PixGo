package com.pixgo.app.core.transfer

import androidx.compose.runtime.Stable
import com.pixgo.app.core.file.GalleryPendingEntry
import com.pixgo.app.core.logging.AppLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicInteger

enum class TransferPriority(val value: Int) {
    LOW(0),
    NORMAL(1),
    HIGH(2),
    URGENT(3)
}

@Stable
data class QueuedTransferTask(
    val id: String,
    val files: List<String>,
    val destinationPaths: List<String> = emptyList(),
    val fileSizes: List<Long> = emptyList(),
    val sourceConnectionType: String = "",
    val sourceCameraAddress: String = "",
    val priority: TransferPriority = TransferPriority.NORMAL,
    val createdAt: Long = System.currentTimeMillis(),
    var status: TransferStatus = TransferStatus.Pending,
    var progress: Int = 0,
    val galleryEntries: Map<Int, GalleryPendingEntry> = emptyMap(),
    val sequenceNumber: Int = sequenceGenerator.getAndIncrement()
) : Comparable<QueuedTransferTask> {

    override fun compareTo(other: QueuedTransferTask): Int {
        val priorityDiff = other.priority.value - this.priority.value
        if (priorityDiff != 0) return priorityDiff
        return this.sequenceNumber - other.sequenceNumber
    }

    companion object {
        private val sequenceGenerator = AtomicInteger(0)
    }
}

class TransferQueue(
    private val appLogger: AppLogger
) {

    private val queue = PriorityBlockingQueue<QueuedTransferTask>()
    private val _queueState = MutableStateFlow<List<QueuedTransferTask>>(emptyList())
    val queueState: StateFlow<List<QueuedTransferTask>> = _queueState.asStateFlow()

    private val _activeTask = MutableStateFlow<QueuedTransferTask?>(null)
    val activeTask: StateFlow<QueuedTransferTask?> = _activeTask.asStateFlow()

    @Synchronized
    fun enqueue(task: QueuedTransferTask): Boolean {
        val added = queue.offer(task)
        if (added) {
            updateQueueState()
            appLogger.debug("TransferQueue", "Enqueued task ${task.id} with priority ${task.priority}")
        }
        return added
    }

    @Synchronized
    fun dequeue(): QueuedTransferTask? {
        val task = queue.poll()
        if (task != null) {
            _activeTask.value = task
            updateQueueState()
            appLogger.debug("TransferQueue", "Dequeued task ${task.id}")
        }
        return task
    }

    @Synchronized
    fun remove(taskId: String): Boolean {
        val removed = queue.removeIf { it.id == taskId }
        if (removed) {
            updateQueueState()
            appLogger.debug("TransferQueue", "Removed task $taskId")
        }
        return removed
    }

    @Synchronized
    fun updatePriority(taskId: String, newPriority: TransferPriority): Boolean {
        val task = queue.find { it.id == taskId } ?: return false
        queue.remove(task)
        val updatedTask = task.copy(priority = newPriority)
        queue.offer(updatedTask)
        updateQueueState()
        appLogger.debug("TransferQueue", "Updated task $taskId priority to $newPriority")
        return true
    }

    @Synchronized
    fun moveUp(taskId: String): Boolean {
        val task = queue.find { it.id == taskId } ?: return false
        val newPriority = when (task.priority) {
            TransferPriority.LOW -> TransferPriority.NORMAL
            TransferPriority.NORMAL -> TransferPriority.HIGH
            TransferPriority.HIGH -> TransferPriority.URGENT
            TransferPriority.URGENT -> TransferPriority.URGENT
        }
        return updatePriority(taskId, newPriority)
    }

    @Synchronized
    fun moveDown(taskId: String): Boolean {
        val task = queue.find { it.id == taskId } ?: return false
        val newPriority = when (task.priority) {
            TransferPriority.URGENT -> TransferPriority.HIGH
            TransferPriority.HIGH -> TransferPriority.NORMAL
            TransferPriority.NORMAL -> TransferPriority.LOW
            TransferPriority.LOW -> TransferPriority.LOW
        }
        return updatePriority(taskId, newPriority)
    }

    @Synchronized
    fun completeActiveTask() {
        _activeTask.value = null
    }

    @Synchronized
    fun updateTaskProgress(taskId: String, progress: Int, status: TransferStatus) {
        if (_activeTask.value?.id == taskId) {
            _activeTask.value = _activeTask.value?.copy(progress = progress, status = status)
        }
        queue.find { it.id == taskId }?.let {
            queue.remove(it)
            queue.offer(it.copy(progress = progress, status = status))
            updateQueueState()
        }
    }

    fun getAllTasks(): List<QueuedTransferTask> {
        val tasks = mutableListOf<QueuedTransferTask>()
        _activeTask.value?.let { tasks.add(it) }
        tasks.addAll(queue.toList().sorted())
        return tasks
    }

    private fun updateQueueState() {
        _queueState.value = queue.toList().sorted()
    }
}
