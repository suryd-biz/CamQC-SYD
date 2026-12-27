package com.syd.camqc.utils

import android.content.Context
import com.syd.camqc.data.local.AppDatabase
import com.syd.camqc.data.local.PhotoRecordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class PendingCaptureJob(
    val appContext: Context,
    val rawPhotoFile: File,
    val projectId: Long,
    val groupId: Long,
    val watermarkData: WatermarkData
)

/**
 * Antrean pemrosesan foto tingkat Aplikasi (bukan terikat Lifecycle UI).
 * Menjamin 100% foto yang dijepret tetap di-watermark dan disimpan ke database
 * meskipun user memotret cepat berturut-turut atau langsung menekan tombol Kembali.
 */
object PhotoCaptureQueue {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channel = Channel<PendingCaptureJob>(Channel.UNLIMITED)

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _completedCount = MutableStateFlow(0)
    val completedCount: StateFlow<Int> = _completedCount.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    init {
        scope.launch {
            for (job in channel) {
                try {
                    val dao = AppDatabase.getInstance(job.appContext).qcDao()
                    val finalFile = WatermarkProcessor.processAndSave(
                        context = job.appContext,
                        rawPhotoFile = job.rawPhotoFile,
                        projectId = job.projectId,
                        groupId = job.groupId,
                        data = job.watermarkData
                    )

                    dao.insertPhoto(
                        PhotoRecordEntity(
                            groupId = job.groupId,
                            filePath = finalFile.absolutePath,
                            asLocation = job.watermarkData.asLocation,
                            status = job.watermarkData.status,
                            latitude = job.watermarkData.latitude,
                            longitude = job.watermarkData.longitude,
                            timestamp = job.watermarkData.timestamp
                        )
                    )
                    _completedCount.value += 1
                    _lastError.value = null
                } catch (e: Exception) {
                    _lastError.value = "Gagal memproses foto: ${e.message}"
                } finally {
                    _pendingCount.value = (_pendingCount.value - 1).coerceAtLeast(0)
                }
            }
        }
    }

    fun enqueue(job: PendingCaptureJob) {
        _pendingCount.value += 1
        channel.trySend(job)
    }

    fun clearError() {
        _lastError.value = null
    }
}
