package org.dmatprep.practice.engagement

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.dmatprep.practice.PrepApplication
import org.dmatprep.practice.R
import org.dmatprep.practice.data.Snapshot

class StudyWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            super.onReceive(context, intent)
            return
        }
        val app = context.applicationContext as PrepApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                publish(app, app.progress.snapshot())
                LocalReminders.schedule(app, app.settings.read())
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun publish(context: Context, stats: Snapshot) {
            val manager = AppWidgetManager.getInstance(context)
            val name = ComponentName(context, StudyWidget::class.java)
            if (manager.getAppWidgetIds(name).isEmpty()) return
            manager.updateAppWidget(name, RemoteViews(context.packageName, R.layout.study_widget).apply {
                setTextViewText(R.id.widget_streak, "${stats.streak}-day streak")
                val accuracy = stats.accuracy?.let { "$it%" } ?: "—"
                setTextViewText(R.id.widget_stats, "${stats.today} solved today · $accuracy accuracy")
                setOnClickPendingIntent(R.id.widget_root, openApp(context))
            })
        }
    }
}
