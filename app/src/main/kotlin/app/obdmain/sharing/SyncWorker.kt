package app.obdmain.sharing

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.obdmain.ObdApplication

class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = if ((applicationContext as ObdApplication).sharing.sync()) Result.success() else Result.retry()
}
