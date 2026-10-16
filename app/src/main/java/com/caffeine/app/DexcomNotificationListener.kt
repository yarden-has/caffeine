package com.caffeine.app

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView

class DexcomNotificationListener : NotificationListenerService() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        GlucoseRepository.loadPersistedReading(
            applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        )
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        scanActiveNotifications()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!DexcomNotificationParser.isDexcomPackage(sbn.packageName)) return
        processStatusBarNotification(sbn)
    }

    fun scanActiveNotifications() {
        val notifications = runCatching { activeNotifications }.getOrNull() ?: return
        notifications
            .filter { DexcomNotificationParser.isDexcomPackage(it.packageName) }
            .sortedBy { it.postTime }
            .forEach { processStatusBarNotification(it) }
    }

    private fun processStatusBarNotification(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val nodes = mutableListOf<ViewNodeText>()

        // 1. Extract from custom RemoteViews (bigContentView or contentView) used by com.dexcom.g7
        val remoteViews: RemoteViews? = notification.bigContentView ?: notification.contentView
        if (remoteViews != null) {
            runCatching {
                val appliedView = remoteViews.apply(applicationContext, null)
                collectViewNodes(appliedView, nodes)
            }
        }

        // 2. Fallback: also include standard notification extras (title, text, bigText, subText)
        notification.extras?.let { extras ->
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            if (!title.isNullOrBlank()) {
                nodes.add(ViewNodeText(idName = "android:title", text = title, contentDescription = null))
            }
            if (!text.isNullOrBlank()) {
                nodes.add(ViewNodeText(idName = "android:text", text = text, contentDescription = null))
            }
            if (!bigText.isNullOrBlank() && bigText != text) {
                nodes.add(ViewNodeText(idName = "android:bigText", text = bigText, contentDescription = null))
            }
        }

        val timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val parsed = DexcomNotificationParser.parseNodes(
            nodes = nodes,
            timestampMillis = timestamp,
            previousReading = GlucoseRepository.currentReading.value
        ) ?: return

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        GlucoseRepository.updateReading(parsed, prefs)
    }

    private fun collectViewNodes(view: View, out: MutableList<ViewNodeText>) {
        if (view.visibility != View.VISIBLE) return

        val idName = runCatching {
            if (view.id != View.NO_ID) view.resources.getResourceEntryName(view.id) else null
        }.getOrNull()
        val contentDesc = view.contentDescription?.toString()

        when (view) {
            is TextView -> {
                val text = view.text?.toString()
                if (!text.isNullOrBlank() || !contentDesc.isNullOrBlank()) {
                    out.add(ViewNodeText(idName = idName, text = text, contentDescription = contentDesc))
                }
            }
            is ImageView -> {
                if (!contentDesc.isNullOrBlank()) {
                    out.add(ViewNodeText(idName = idName, text = null, contentDescription = contentDesc))
                }
            }
            is ViewGroup -> {
                if (!contentDesc.isNullOrBlank()) {
                    out.add(ViewNodeText(idName = idName, text = null, contentDescription = contentDesc))
                }
                for (i in 0 until view.childCount) {
                    collectViewNodes(view.getChildAt(i), out)
                }
            }
        }
    }

    companion object {
        const val PREFS_NAME = "caffeine_glucose_prefs"

        @Volatile
        private var instance: DexcomNotificationListener? = null

        fun requestActiveScan(context: Context) {
            instance?.scanActiveNotifications() ?: runCatching {
                requestRebind(ComponentName(context, DexcomNotificationListener::class.java))
            }
        }

        fun isPermissionGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val myComponent = ComponentName(context, DexcomNotificationListener::class.java)
            return enabledListeners.split(":").any {
                ComponentName.unflattenFromString(it) == myComponent
            }
        }
    }
}
