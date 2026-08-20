package com.demo.smartstudent

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class StudyTimerService : Service() {
    companion object {
        private const val TAG = "StudyTimerService"

        const val ACTION_START = "com.demo.smartstudent.action.START_TIMER"
        const val ACTION_STOP = "com.demo.smartstudent.action.STOP_TIMER"

        const val ACTION_TIMER_TICK = "com.demo.smartstudent.TIMER_TICK"
        const val EXTRA_ELAPSED_SECONDS = "extra_elapsed_seconds"
        const val EXTRA_IS_RUNNING = "extra_is_running"

        private const val CHANNEL_ID = "study_timer_channel"
        private const val CHANNEL_NAME = "Study Timer"

        private const val NOTIFICATION_ID = 1001

        fun formatTime(totalSeconds: Long): String {
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    inner class TimerBinder : Binder() {
        fun getService(): StudyTimerService = this@StudyTimerService
    }

    private val binder = TimerBinder()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var timerJob: Job? = null

    @Volatile
    private var elapsedSeconds: Long = 0L

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "onCreate")
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand action=${intent?.action}")

        when (intent?.action) {
            ACTION_STOP -> {
                stopTimer()

                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startTimer()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.d(TAG, "onBind")
        return binder
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        timerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    fun getElapsedSeconds(): Long = elapsedSeconds

    fun isRunning(): Boolean = timerJob?.isActive == true

    fun startTimer() {
        val notification = buildNotification(elapsedSeconds)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (isRunning()) {
            Log.d(TAG, "Timer already running - ignoring duplicate start")
            return
        }

        elapsedSeconds = 0L

        timerJob = serviceScope.launch {
            while (isActive) {
                delay(1_000L)
                elapsedSeconds++

                notificationManager.notify(NOTIFICATION_ID, buildNotification(elapsedSeconds))

                broadcastTick(elapsedSeconds, running = true)
            }
        }
    }

    fun stopTimer() {
        Log.d(TAG, "stopTimer at $elapsedSeconds seconds")
        timerJob?.cancel()
        timerJob = null

        elapsedSeconds = 0L
        broadcastTick(elapsedSeconds, running = false)

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows your ongoing study session timer"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(seconds: Long): android.app.Notification {
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, StudyTimerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Study session in progress")
            .setContentText("Elapsed: ${formatTime(seconds)}")
            .setSmallIcon(R.drawable.ic_timer)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun broadcastTick(seconds: Long, running: Boolean) {
        val tick = Intent(ACTION_TIMER_TICK).apply {
            setPackage(packageName)
            putExtra(EXTRA_ELAPSED_SECONDS, seconds)
            putExtra(EXTRA_IS_RUNNING, running)
        }
        sendBroadcast(tick)
    }
}
