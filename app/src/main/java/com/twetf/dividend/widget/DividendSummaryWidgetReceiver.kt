package com.twetf.dividend.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Receiver for Widget A: 領息小卡 (2x2 resizable).
 * Class name is registered in AndroidManifest.xml and must remain unchanged.
 */
class DividendSummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DividendSummaryWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.ensurePeriodicWork(context)
    }
}
