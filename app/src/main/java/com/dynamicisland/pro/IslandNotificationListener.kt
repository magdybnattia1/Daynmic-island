package com.dynamicisland.pro

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.Locale

class IslandNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if(sbn.packageName==packageName) return
        val extras=sbn.notification.extras
        val title=extras.getCharSequence("android.title")?.toString().orEmpty()
        val body=extras.getCharSequence("android.text")?.toString().orEmpty()
        if(title.isBlank() && body.isBlank()) return

        // Do not mirror Android's own overlay-permission warning inside the island.
        val raw=(title+" "+body+" "+sbn.packageName).lowercase(Locale.ROOT)
        val systemOverlayWarning=listOf(
            "displaying over other apps",
            "display over other apps",
            "نظام الأندرويد",
            "معروض فوق شاشات التطبيقات",
            "الظهور فوق التطبيقات",
            "android"
        ).any{raw.contains(it)}
        if(systemOverlayWarning) return

        val app=try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName,0)).toString()
        } catch (_:Exception) { sbn.packageName }
        sendBroadcast(
            Intent(IslandService.ACTION_NOTIFICATION).setPackage(packageName)
                .putExtra("title","$app • $title")
                .putExtra("body",body)
        )
    }
}
