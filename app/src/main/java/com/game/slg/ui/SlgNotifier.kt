package com.game.slg.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.game.slg.MainActivity

/**
 * 로컬 알림 — v0.12.0
 *
 * 사용자 요청(2026-11-29):
 *  *"절기 완료·외곽 습격 로컬 알림 (안드로이드 POST_NOTIFICATIONS 권한 존중)."*
 *
 * 규칙
 *  · 알림은 화면에 보이지 않는 사이에 결정된 결과(절기 진행·외곽 습격)를 나중에 확인하는 장치다.
 *  · 안드로이드 13(API 33)부터는 POST_NOTIFICATIONS 런타임 권한이 있어야 뜨므로,
 *    권한이 없으면 알림을 조용히 건너뛴다(게임은 그대로 진행된다).
 *  · 채널은 절기 / 습격 둘로 나눠 사용자가 끌 수 있게 한다.
 */
data class SlgLocalNotification(
    val id: Int,
    val channel: String,
    val title: String,
    val body: String,
    /** 알림을 누르면 열 화면 */
    val targetTab: MainTab = MainTab.MAP,
    val targetSub: Int = 0,
    val targetInner: Int = 0
)

class SlgNotifier(private val context: Context) {

    /** 알림 채널 만들기 — 앱 시작 시 한 번 */
    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        listOf(
            CHANNEL_SEASON to "절기 진행",
            CHANNEL_RAID to "외곽 습격"
        ).forEach { (id, name) ->
            if (manager.getNotificationChannel(id) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "《단일 연방의 황혼》 — $name 알림"
                    }
                )
            }
        }
    }

    /** 알림 권한이 있는지 — 13 미만은 항상 참 */
    fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 알림 1건을 띄운다.
     * @return 실제로 띄웠는지 (권한이 없으면 false)
     */
    fun post(notification: SlgLocalNotification): Boolean {
        if (!canNotify()) return false
        ensureChannels()
        // 알림을 누르면 앱이 열린다 — 어느 화면으로 갈지는 게임이 이어서 판단한다
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_TAB, notification.targetTab.name)
            putExtra(EXTRA_TARGET_SUB, notification.targetSub)
            putExtra(EXTRA_TARGET_INNER, notification.targetInner)
        }
        val pending = PendingIntent.getActivity(
            context,
            notification.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, notification.channel)
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .setContentTitle(notification.title)
            .setContentText(notification.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        return try {
            NotificationManagerCompat.from(context).notify(notification.id, builder.build())
            true
        } catch (_: SecurityException) {
            // 권한이 도중에 회수된 경우 — 게임 흐름은 그대로 둔다
            false
        }
    }

    companion object {
        const val CHANNEL_SEASON = "slg_season"
        const val CHANNEL_RAID = "slg_raid"
        const val EXTRA_TARGET_TAB = "slg_target_tab"
        const val EXTRA_TARGET_SUB = "slg_target_sub"
        const val EXTRA_TARGET_INNER = "slg_target_inner"
    }
}
