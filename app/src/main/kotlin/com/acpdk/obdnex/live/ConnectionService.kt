package com.acpdk.obdnex.live

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import com.acpdk.obdnex.ObdApplication
import com.acpdk.obdnex.R
import com.acpdk.obdnex.connection.ConnectionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps the app running while it is connected to the car or recording, with the screen off or another app in front,
 * so Android neither freezes it nor drops the adapter. The notification says what is going on and stops it.
 * The processor is kept awake only while a recording runs.
 */
class ConnectionService : Service() {

    private var lock: PowerManager.WakeLock? = null
    private var watching: Job? = null
    private val app get() = application as ObdApplication

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            STOP_RECORDING -> app.recorder.stop()
            DISCONNECT -> {
                app.recorder.stop()
                app.connection.disconnect()
            }
        }
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(app.connection.state.value, app.recorder.capture.value), TYPE)
        }.isSuccess
        if (!started) {
            running = false
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        if (watching == null) watching = app.scope.launch { watch() }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        combine(app.connection.state, app.recorder.capture) { state, capture -> state to capture }
            .distinctUntilChanged()
            .collect { (state, capture) ->
                if (!needed(state, capture != null)) {
                    stop()
                    return@collect
                }
                hold(capture != null)
                getSystemService<NotificationManager>()?.notify(NOTIFICATION, notification(state, capture))
            }
    }

    private fun hold(awake: Boolean) {
        if (awake && lock == null) {
            lock = getSystemService<PowerManager>()?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "obdnex:recording")?.apply { acquire(LONGEST) }
        } else if (!awake) {
            lock?.takeIf { it.isHeld }?.release()
            lock = null
        }
    }

    private fun stop() {
        running = false
        hold(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        watching?.cancel()
        watching = null
        hold(false)
        super.onDestroy()
    }

    private fun notification(state: ConnectionState, capture: Capture?) = run {
        getSystemService<NotificationManager>()?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.connection_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val builder = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(if (capture != null) R.drawable.ic_recording else R.drawable.ic_connected)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
        if (capture != null) {
            builder.setContentTitle(getString(R.string.recording_notification))
                .setContentText(getString(R.string.recording_notification_text))
                .setUsesChronometer(true)
                .setWhen(capture.since)
                .setShowWhen(true)
                .addAction(0, getString(R.string.stop_recording), action(STOP_RECORDING, 1))
        } else {
            val adapter = (state as? ConnectionState.Connected)?.adapter
            builder.setContentTitle(getString(if (state is ConnectionState.Connecting) R.string.connecting else R.string.connected_notification))
                .setContentText(adapter?.let { getString(R.string.connected_notification_text, it) } ?: getString(R.string.recording_notification_text))
                .setShowWhen(false)
                .addAction(0, getString(R.string.disconnect), action(DISCONNECT, 2))
        }
        builder.build()
    }

    private fun action(name: String, code: Int) =
        PendingIntent.getService(this, code, Intent(this, ConnectionService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    companion object {
        private const val STOP_RECORDING = "stop"
        private const val DISCONNECT = "disconnect"
        private const val CHANNEL = "connection"
        private const val NOTIFICATION = 1
        private const val LONGEST = 12 * 60 * 60 * 1000L
        private val TYPE = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0

        @Volatile
        private var running = false

        fun needed(state: ConnectionState, recording: Boolean) = recording || state is ConnectionState.Connected || state == ConnectionState.Connecting

        /** Starts the service while the app is in front, as a connection or a recording begins. Android refuses it from behind. */
        fun start(context: Context) {
            if (running) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, ConnectionService::class.java)) }
        }
    }
}
