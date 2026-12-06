package io.github.sdnick484.heyclaude.turn

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import io.github.sdnick484.heyclaude.R
import io.github.sdnick484.heyclaude.notify.Notifier

/**
 * Keeps the process alive while a turn waits on the relay, which can take a minute: a
 * short foreground service (Android 14 and later), one turn at a time on [Turns.executor].
 */
class TurnService : Service() {
    private var pending = 0
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val text = intent?.getStringExtra(EXTRA_TEXT)
        if (text == null) {
            if (pending == 0) stopSelf(startId)
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID_RUNNING, workingNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        // Re-posting ends the "sending" spinner in the phone's shade, without announcing anything.
        Notifier.refreshIfShowing(applicationContext)
        pending++
        Turns.executor.execute {
            try {
                runTurn(applicationContext, text)
            } finally {
                mainExecutor.execute { onTurnDone() }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // A short service has about three minutes; a turn takes at most about one.
        stopSelf()
    }

    /** What Android 14 calls instead of the two-argument form. */
    @Deprecated("Replaced by onTimeout(Int, Int) in Android 15")
    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    private fun onTurnDone() {
        pending--
        if (pending == 0) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
        }
    }

    private fun workingNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, getString(R.string.channel_running), NotificationManager.IMPORTANCE_LOW),
        )
        return Notification.Builder(this, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_bubble)
            .setContentTitle(getString(R.string.working_on_it))
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }

    companion object {
        private const val EXTRA_TEXT = "text"
        private const val CHANNEL_RUNNING = "turn_running"
        private const val NOTIFICATION_ID_RUNNING = 2

        /** Runs a turn for what the driver said. Returns at once; the reply arrives as a notification. */
        fun start(context: Context, text: String) {
            val app = context.applicationContext
            try {
                app.startForegroundService(Intent(app, TurnService::class.java).putExtra(EXTRA_TEXT, text))
            } catch (_: ForegroundServiceStartNotAllowedException) {
                // Not allowed from here. Run it anyway rather than drop what the driver said.
                Log.w(TurnRunner.TAG, "foreground service refused; running the turn without one")
                Turns.executor.execute { runTurn(app, text) }
            }
        }

        private fun runTurn(app: Context, text: String) {
            Turns.runner(app).run(text)
            Notifier.post(app, alert = true)
        }
    }
}
