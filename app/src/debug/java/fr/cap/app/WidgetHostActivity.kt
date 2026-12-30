package fr.cap.app

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.FrameLayout

/**
 * Faux écran d'accueil pour essayer le widget (version de débogage seulement).
 * adb shell appwidget grantbind --package fr.cap.app --user 0
 */
class WidgetHostActivity : Activity() {
    private val host by lazy { AppWidgetHost(applicationContext, 1) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = AppWidgetManager.getInstance(this)
        val id = host.allocateAppWidgetId()
        check(manager.bindAppWidgetIdIfAllowed(id, ComponentName(this, CapWidget::class.java))) { "Lancer appwidget grantbind d'abord" }
        val view = host.createView(applicationContext, id, manager.getAppWidgetInfo(id))
        val d = resources.displayMetrics.density
        setContentView(FrameLayout(this).apply {
            fitsSystemWindows = true
            addView(view, FrameLayout.LayoutParams((340 * d).toInt(), (320 * d).toInt()))
        })
    }

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { host.stopListening(); super.onStop() }
    override fun onDestroy() { host.deleteHost(); super.onDestroy() }
}
