package com.example.module_4_prac_8

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.*
import com.example.module_4_prac_8.workers.CompressWorker
import com.example.module_4_prac_8.workers.UploadWorker
import com.example.module_4_prac_8.workers.WatermarkWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class ProcessingState {
    data object Idle : ProcessingState()
    data class Processing(
        val step: String,
        val stepDescription: String,
        val progress: Int
    ) : ProcessingState()
    data class Success(
        val filePath: String,
        val cloudUrl: String
    ) : ProcessingState()
    data class Error(val message: String) : ProcessingState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val workManager = WorkManager.getInstance(application)

    private val _state = MutableStateFlow<ProcessingState>(ProcessingState.Idle)
    val state: StateFlow<ProcessingState> = _state.asStateFlow()

    companion object {
        private const val WORK_CHAIN_NAME = "photo_processing_chain"
    }

    fun startProcessing(simulateError: Boolean = false) {
        _state.value = ProcessingState.Processing(
            step = "compress",
            stepDescription = "Сжимаем фото...",
            progress = 0
        )

        val compressWork = OneTimeWorkRequestBuilder<CompressWorker>()
            .setInputData(workDataOf(CompressWorker.KEY_SIMULATE_ERROR to simulateError))
            .build()

        val watermarkWork = OneTimeWorkRequestBuilder<WatermarkWorker>()
            .build()

        val uploadWork = OneTimeWorkRequestBuilder<UploadWorker>()
            .build()

        workManager.beginUniqueWork(
            WORK_CHAIN_NAME,
            ExistingWorkPolicy.REPLACE,
            compressWork
        )
            .then(watermarkWork)
            .then(uploadWork)
            .enqueue()

        observeWorker(compressWork.id, "compress", "Сжимаем фото...")
        observeWorker(watermarkWork.id, "watermark", "Добавляем водяной знак...")
        observeWorker(uploadWork.id, "upload", "Загружаем в облако...")
    }

    private fun observeWorker(
        workId: java.util.UUID,
        step: String,
        description: String
    ) {
        viewModelScope.launch {
            workManager.getWorkInfoByIdFlow(workId).collect { workInfo ->
                workInfo?.let { info ->
                    when (info.state) {
                        WorkInfo.State.RUNNING -> {
                            val progress = info.progress.getInt(CompressWorker.KEY_PROGRESS, 0)
                            _state.value = ProcessingState.Processing(
                                step = step,
                                stepDescription = description,
                                progress = progress
                            )
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            if (step == "upload") {
                                val filePath = info.outputData.getString(UploadWorker.KEY_FILE_PATH) ?: "Неизвестный путь"
                                val cloudUrl = info.outputData.getString(UploadWorker.KEY_CLOUD_URL) ?: "Неизвестный URL"
                                _state.value = ProcessingState.Success(filePath, cloudUrl)
                            }
                        }
                        WorkInfo.State.FAILED -> {
                            val error = info.outputData.getString("error") ?: "Неизвестная ошибка"
                            _state.value = ProcessingState.Error(error)
                            workManager.cancelUniqueWork(WORK_CHAIN_NAME)
                        }
                        WorkInfo.State.CANCELLED -> {
                            _state.value = ProcessingState.Error("Операция отменена")
                        }
                        else -> { }
                    }
                }
            }
        }
    }

    fun cancelProcessing() {
        workManager.cancelUniqueWork(WORK_CHAIN_NAME)
        _state.value = ProcessingState.Idle
    }

    fun reset() {
        _state.value = ProcessingState.Idle
    }
}
