package com.acpdk.obdnex.sharing

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.acpdk.obdnex.ObdApplication

class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = if ((applicationContext as ObdApplication).sharing.sync()) Result.success() else Result.retry()
}
