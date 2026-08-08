package com.pixgo.app.core.data

import com.pixgo.app.data.ConnectionLog
import com.pixgo.app.data.ConnectionLogDao
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionLogRepository @Inject constructor(
    private val connectionLogDao: ConnectionLogDao
) {
    suspend fun getAll(): List<ConnectionLog> = connectionLogDao.getAll()

    suspend fun getRecent(cutoff: Long): List<ConnectionLog> = connectionLogDao.getRecent(cutoff)

    suspend fun insert(log: ConnectionLog) = connectionLogDao.insert(log)

    suspend fun deleteAll() = connectionLogDao.deleteAll()
}
