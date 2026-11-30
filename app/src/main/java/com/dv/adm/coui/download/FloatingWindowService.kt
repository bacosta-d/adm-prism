package com.dv.adm.coui.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dv.adm.coui.MainActivity
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.model.DownloadStatus
import com.dv.adm.coui.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating download monitor migrated from ADM's top-window feature.
 * Requires SYSTEM_ALERT_WINDOW; shows up to three active tasks over other apps.
 */
class FloatingWindowService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var root: View? = null
    private var rows: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var lastSignature: String? = null
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(applicationContext)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        if (!Settings.canDrawOverlays(this)) {
            SettingsStore.update { it.copy(floatingWindow = false) }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (root == null) {
            showWindow()
            scope.launch {
                DownloadStore.items.collect { render(it) }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        root?.let { view -> runCatching { windowManager?.removeView(view) } }
        root = null
        super.onDestroy()
    }

    private fun showWindow() {
        val manager = getSystemService(WindowManager::class.java)
        windowManager = manager
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#E6212124"))
            }
            elevation = dp(8).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "ADM"
            setTextColor(Color.WHITE)
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val close = TextView(this).apply {
            text = "×"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(dp(8), 0, dp(4), 0)
            setOnClickListener {
                SettingsStore.update { it.copy(floatingWindow = false) }
                stopSelf()
            }
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(close)
        container.addView(header)

        val rowsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(rowsContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ))
        rows = rowsContainer

        val layoutParams = WindowManager.LayoutParams(
            dp(280),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(160)
        }
        params = layoutParams

        container.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = layoutParams.x
                    startY = layoutParams.y
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) dragging = true
                    if (dragging) {
                        layoutParams.x = startX + dx
                        layoutParams.y = startY + dy
                        runCatching { manager.updateViewLayout(container, layoutParams) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging) {
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                            ),
                        )
                    }
                    true
                }
                else -> true
            }
        }
        manager.addView(container, layoutParams)
        root = container
        render(DownloadStore.items.value)
    }

    private fun render(items: List<com.dv.adm.coui.model.DownloadItem>) {
        val container = rows ?: return
        val i = I18n(resolveLanguage(SettingsStore.state.value.language))
        val active = items.filter { it.status == DownloadStatus.Downloading }.take(3)
        val signature = active.joinToString("|") {
            "${it.id}:${it.progress}:${it.name}"
        } + ":" + items.size
        if (signature == lastSignature) return
        lastSignature = signature

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        root?.visibility = if (active.isEmpty()) View.GONE else View.VISIBLE
        container.removeAllViews()
        if (active.isEmpty()) {
            container.addView(TextView(this).apply {
                text = i.t("No active downloads")
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 10f
                setPadding(0, dp(4), 0, 0)
            })
            return
        }
        active.forEach { item ->
            val line = TextView(this).apply {
                text = i.f("%s  %d%%", item.name, (item.progress * 100).toInt())
                setTextColor(Color.WHITE)
                textSize = 10f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, dp(4), 0, dp(2))
            }
            val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = (item.progress * 100).toInt()
                progressTintList = ColorStateList.valueOf(Color.parseColor("#5AA9FF"))
                progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#33FFFFFF"))
            }
            container.addView(line)
            container.addView(progress, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(3),
            ))
        }
        if (items.count { it.status == DownloadStatus.Downloading } > active.size) {
            container.addView(TextView(this).apply {
                text = i.f("%d active", items.count { it.status == DownloadStatus.Downloading })
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 9f
                setPadding(0, dp(3), 0, 0)
            })
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Floating window", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            },
        )
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download_done)
        .setContentTitle("ADM")
        .setContentText(I18n(resolveLanguage(SettingsStore.state.value.language)).t("Floating window"))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .build()

    companion object {
        private const val CHANNEL_ID = "adm_floating"
        private const val NOTIFICATION_ID = 9200

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, FloatingWindowService::class.java),
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingWindowService::class.java))
        }
    }
}
