package com.example.module_4_prac_8.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.delay

class WatermarkWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_PROGRESS = "progress"
        const val KEY_STEP = "step"
        const val KEY_FILE_PATH = "file_path"
        const val KEY_SIMULATE_ERROR = "simulate_error"
    }

    override suspend fun doWork(): Result {
        val inputPath = inputData.getString(CompressWorker.KEY_FILE_PATH)
            ?: return Result.failure(workDataOf("error" to "Не получен путь к сжатому файлу"))

        val simulateError = inputData.getBoolean(KEY_SIMULATE_ERROR, false)

        for (progress in 0..100 step 10) {
            setProgress(workDataOf(
                KEY_PROGRESS to progress,
                KEY_STEP to "watermark"
            ))
            delay(150)
        }

        if (simulateError) {
            return Result.failure(workDataOf("error" to "Ошибка добавления водяного знака"))
        }

        val watermarkedPath = inputPath.replace("compressed_", "watermarked_")

        return Result.success(workDataOf(KEY_FILE_PATH to watermarkedPath))
    }
}
