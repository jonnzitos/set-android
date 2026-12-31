package com.set.app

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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.set.app.data.SetRepository

/**
 * Mantém o treino ativo em segundo plano com uma notificação persistente.
 * O progresso em si fica no banco (treino ativo); este serviço garante que o
 * processo continue vivo e oferece um atalho de volta para a sessão.
 */
class ActiveSessionService : Service() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val workoutName = intent?.getStringExtra(EXTRA_WORKOUT_NAME)
        if (workoutName != null) {
            val startedAt = intent.getLongExtra(EXTRA_STARTED_AT, System.currentTimeMillis())
            postForeground(workoutName, startedAt)
            return START_STICKY
        }

        // Reinício pelo sistema sem extras: retoma a partir do treino persistido.
        val active = runCatching { SetRepository.get(applicationContext).activeSession() }.getOrNull()
        if (active == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        postForeground(active.workoutName, active.startedAt)
        return START_STICKY
    }

    private fun postForeground(workoutName: String, startedAt: Long) {
        val notification = buildNotification(workoutName, startedAt)
        // O tipo "specialUse" só existe a partir do Android 14 (API 34).
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(workoutName: String, startedAt: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ACTIVE_SESSION, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_fitness)
            .setContentTitle("Treino em andamento")
            .setContentText(workoutName)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun createChannel() {
        // minSdk 26: canais de notificação existem em todas as versões suportadas.
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Treino em andamento",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notificação persistente enquanto há um treino ativo"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "active_session"
        private const val NOTIFICATION_ID = 1001
        private const val EXTRA_WORKOUT_NAME = "workout_name"
        private const val EXTRA_STARTED_AT = "started_at"

        fun start(context: Context, workoutName: String, startedAt: Long) {
            val intent = Intent(context, ActiveSessionService::class.java).apply {
                putExtra(EXTRA_WORKOUT_NAME, workoutName)
                putExtra(EXTRA_STARTED_AT, startedAt)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ActiveSessionService::class.java))
        }
    }
}
