package com.twetf.dividend.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

/**
 * Receiver for Widget B: 資產含息摘要 (4x2 resizable).
 * Class name is registered in AndroidManifest.xml and must remain unchanged.
 */
class PortfolioSummaryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PortfolioSummaryWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.ensurePeriodicWork(context)
    }
}
