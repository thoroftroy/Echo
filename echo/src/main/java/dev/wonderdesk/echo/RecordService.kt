package dev.wonderdesk.echo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The take in progress. It lives outside the screen, so switching tabs, turning the screen off or leaving the app
 * does not stop or silence it; only Stop does.
 */
object RecSession {
    var rec by mutableStateOf<Recorder?>(null)
    var project by mutableStateOf<Project?>(null)
    var paused by mutableStateOf(false)
    var beat by mutableIntStateOf(-1)
    var peak by mutableFloatStateOf(0f)
    var level by mutableFloatStateOf(0f)
    var rate = 48000
    val metronome = Metronome()
    val active get() = rec != null

    fun setPaused(c: Context, p: Boolean) { paused = p; rec?.paused = p; RecordService.refresh(c) }
}

/** Keeps the microphone open while Echo is out of sight. Android hands a background app silence unless one of these is running. */
class RecordService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> RecSession.setPaused(this, !RecSession.paused)
        }
        if (!RecSession.active) { stopSelf(); return START_NOT_STICKY }
        val n = build(this)
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(ID, n) }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL = "echo-recording"
        private const val ID = 0xEC40
        private const val ACTION_PAUSE = "dev.wonderdesk.echo.PAUSE"
        fun start(c: Context) {
            runCatching { c.startService(Intent(c, RecordService::class.java)) } // not startForegroundService: that one crashes the app if the main thread stalls before promotion
        }
        fun stop(c: Context) { runCatching { c.stopService(Intent(c, RecordService::class.java)) } }
        /** Redraw the notification after a pause or resume. */
        fun refresh(c: Context) {
            if (!RecSession.active) return
            runCatching { c.getSystemService(NotificationManager::class.java).notify(ID, build(c)) }
        }

        private fun build(c: Context): Notification {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null)
                nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW).apply { description = "Shows while Echo is recording"; setSound(null, null) })
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(ACTION_OPEN_RECORDING).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val pause = PendingIntent.getService(c, 1, Intent(c, RecordService::class.java).setAction(ACTION_PAUSE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val paused = RecSession.paused
            return Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle(if (paused) "Recording paused" else "Recording")
                .setContentText("Tap to go back to Echo and stop when you are done.")
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .apply { if (!paused) { setWhen(System.currentTimeMillis() - (RecSession.rec?.frames ?: 0L) * 1000L / RecSession.rate); setUsesChronometer(true); setShowWhen(true) } else setShowWhen(false) }
                .addAction(Notification.Action.Builder(null, if (paused) "Resume" else "Pause", pause).build())
                .build()
        }
        const val ACTION_OPEN_RECORDING = "dev.wonderdesk.echo.OPEN_RECORDING"
    }
}
