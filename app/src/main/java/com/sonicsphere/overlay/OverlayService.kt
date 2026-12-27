package com.sonicsphere.overlay

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.sonicsphere.R
import com.sonicsphere.core.profiles.Profile
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating overlay for Sonic Sphere, independent from the home-screen widgets.
 *
 * Built with plain Android views (no Compose) so it can live in a
 * TYPE_APPLICATION_OVERLAY window without a lifecycle owner. The overlay only
 * reflects the real state published by [EngineHub]: when no stream is being
 * processed it says so explicitly.
 *
 * The overlay is started explicitly by the user (Settings screen) after the
 * SYSTEM_ALERT_WINDOW permission has been granted. If the permission is
 * missing, the service stops immediately and shows nothing.
 */
class OverlayService : Service() {

    companion object {
        private const val TAG = "SonicOverlay"
        const val ACTION_SHOW = "com.sonicsphere.action.OVERLAY_SHOW"
        const val ACTION_HIDE = "com.sonicsphere.action.OVERLAY_HIDE"

        private const val PREFS = "sonic_sphere_prefs"
        private const val CHANNEL_ID = "sonic_overlay"
        private const val NOTIF_ID = 4102
        private const val KEY_X = "overlay_x"
        private const val KEY_Y = "overlay_y"
        private const val KEY_COLLAPSED = "overlay_collapsed"

        private const val HIDE_DURATION_MS = 60_000L

        private const val COLOR_PANEL = 0xD90B0F1A.toInt()
        private const val COLOR_ACCENT = 0xFF38BDF8.toInt()
        private const val COLOR_TEXT = 0xFFF1F5F9.toInt()
        private const val COLOR_SECONDARY = 0xFF94A3B8.toInt()
        private const val COLOR_SUCCESS = 0xFF34D399.toInt()
        private const val COLOR_WARNING = 0xFFFBBF24.toInt()
        private const val COLOR_BTN = 0xFF1E293B.toInt()
        private const val COLOR_BTN_STROKE = 0xFF334155.toInt()
        private const val COLOR_BTN_ACTIVE = 0xFF0C4A6E.toInt()
        private const val COLOR_CHIP_ACTIVE = 0xFF155E75.toInt()
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var wm: WindowManager
    private lateinit var hub: EngineHub
    private val mainHandler = Handler(Looper.getMainLooper())
    private var scope: CoroutineScope? = null
    private var collectorsStarted = false

    private var overlayView: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var statusView: TextView? = null
    private var modeView: TextView? = null
    private val spatialModeBtns = mutableListOf<TextView>()
    private var lastModeChipKey = ""
    private var intensityLabel: TextView? = null
    private var intensityBar: SeekBar? = null
    private var bypassBtn: TextView? = null
    private var playBtn: TextView? = null
    private var mixBtn: TextView? = null
    private var smartBtn: TextView? = null
    private var favsContainer: LinearLayout? = null
    private var dotView: View? = null

    private var collapsed = true
    private var temporarilyHidden = false
    private var seekingIntensity = false

    // Last rendered values, to avoid useless view updates at 20 Hz.
    private var lastStatusKey = ""
    private var lastModeKey = ""
    private var lastButtonsKey = ""
    private var lastDotColor = 0
    private var lastIntensityProgress = -1
    private var lastFavKey = ""

    private var dragInitialX = 0
    private var dragInitialY = 0
    private var dragDownRawX = 0f
    private var dragDownRawY = 0f
    private var dragging = false
    private val touchSlop: Int by lazy { ViewConfiguration.get(this).scaledTouchSlop }

    private val hideRunnable = Runnable {
        if (temporarilyHidden) {
            temporarilyHidden = false
            overlayView?.visibility = View.VISIBLE
        }
    }

    /**
     * Android 10+ : si l'utilisateur retire SYSTEM_ALERT_WINDOW pendant que l'overlay est
     * affiché, le système masque la fenêtre sans arrêter le service. On écoute l'AppOp pour
     * fermer proprement l'overlay (et non laisser un service fantôme avec un toggle « actif »).
     */
    private val overlayOpListener = AppOpsManager.OnOpChangedListener { _, _ ->
        if (overlayView != null && !Settings.canDrawOverlays(this)) {
            mainHandler.post { onOverlayPermissionLost() }
        }
    }

    private fun onOverlayPermissionLost() {
        if (overlayView == null && !collectorsStarted) return
        Log.w(TAG, "SYSTEM_ALERT_WINDOW revoked: closing overlay")
        removeOverlay()
        if (::hub.isInitialized) runCatching { hub.onOverlayClosedByUser() }
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        hub = try {
            if (!EngineHub.isInitialised()) EngineHub.init(applicationContext)
            EngineHub.get()
        } catch (t: Throwable) {
            Log.e(TAG, "EngineHub unavailable", t)
            stopSelf()
            return
        }
        collapsed = prefs.getBoolean(KEY_COLLAPSED, true)
        if (::hub.isInitialized) {
            runCatching {
                val appOps = getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                appOps?.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, overlayOpListener)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_SHOW
        if (!::hub.isInitialized) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (action == ACTION_HIDE) {
            removeOverlay()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "SYSTEM_ALERT_WINDOW not granted: overlay not shown")
            removeOverlay()
            runCatching {
                hub.onOverlayServiceState(false, "Permission « Afficher par-dessus les autres applications » absente ou refusée. Android 16 peut aussi restreindre ce réglage sensible pour une application installée hors magasin.")
            }
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            // Foreground service promotion (Android 8+): keeps the overlay alive above other
            // apps even when no audio service is running. Must happen within 5 s of start.
            promoteToForeground()
            showOverlay()
            startCollectors()
            // v0.8: the hub only reports "active" once the window is really attached.
            runCatching { hub.onOverlayServiceState(true) }
        } catch (t: Throwable) {
            Log.e(TAG, "overlay could not be displayed", t)
            removeOverlay()
            runCatching {
                hub.onOverlayServiceState(false, "Android a refusé d'afficher l'overlay (autorisation retirée ou restriction système). L'application reste utilisable sans overlay.")
            }
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** v0.7.4: promotes the overlay to a foreground service with a low-importance notification. */
    private fun promoteToForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(CHANNEL_ID, getString(R.string.ow_overlay_title), NotificationManager.IMPORTANCE_LOW)
            ch.description = "Contrôle flottant Sonic Sphere au-dessus des autres applications"
            ch.setShowBadge(false)
            nm.createNotificationChannel(ch)
        }
        val openIntent = Intent().setClassName(packageName, "com.sonicsphere.ui.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sphere)
            .setContentTitle(getString(R.string.ow_overlay_title))
            .setContentText("Overlay flottant actif — toucher pour ouvrir Sonic Sphere")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        clampIntoBounds()
    }

    override fun onDestroy() {
        runCatching {
            (getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager)?.stopWatchingMode(overlayOpListener)
        }
        mainHandler.removeCallbacksAndMessages(null)
        removeOverlay()
        scope?.cancel()
        scope = null
        collectorsStarted = false
        // Whatever stopped the service (user, missing permission, error), the hub must not keep
        // claiming that the overlay is enabled.
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        if (::hub.isInitialized) runCatching { hub.onOverlayClosedByUser() }
        super.onDestroy()
    }

    // ------------------------------------------------------------------ collecting state

    private fun startCollectors() {
        if (collectorsStarted) return
        collectorsStarted = true
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = s
        s.launch {
            hub.state.collect { state -> runCatching { updateUi(state) } }
        }
        s.launch {
            hub.profiles.collect { profiles -> runCatching { renderFavorites(profiles, hub.state.value.activeProfileId) } }
        }
    }

    // ------------------------------------------------------------------ window management

    private fun showOverlay() {
        if (overlayView != null) {
            temporarilyHidden = false
            mainHandler.removeCallbacks(hideRunnable)
            overlayView?.visibility = View.VISIBLE
            return
        }
        val root = buildOverlayView()
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(KEY_X, dp(12))
            y = prefs.getInt(KEY_Y, dp(180))
            alpha = 0.96f
        }
        wm.addView(root, p)
        overlayView = root
        params = p
        setCollapsed(collapsed, persist = false)
        root.post {
            clampIntoBounds()
            updateUi(hub.state.value)
            renderFavorites(hub.profiles.value, hub.state.value.activeProfileId)
        }
    }

    private fun removeOverlay() {
        mainHandler.removeCallbacks(hideRunnable)
        temporarilyHidden = false
        val v = overlayView ?: return
        overlayView = null
        try {
            wm.removeViewImmediate(v)
        } catch (t: Throwable) {
            Log.w(TAG, "removeView failed", t)
        }
        bubbleView = null
        panelView = null
        statusView = null
        modeView = null
        intensityLabel = null
        intensityBar = null
        bypassBtn = null
        playBtn = null
        mixBtn = null
        smartBtn = null
        favsContainer = null
        dotView = null
        spatialModeBtns.clear()
        lastModeChipKey = ""
        lastStatusKey = ""
        lastModeKey = ""
        lastButtonsKey = ""
        lastDotColor = 0
        lastIntensityProgress = -1
        lastFavKey = ""
    }

    private fun setCollapsed(value: Boolean, persist: Boolean = true) {
        collapsed = value
        bubbleView?.visibility = if (value) View.VISIBLE else View.GONE
        panelView?.visibility = if (value) View.GONE else View.VISIBLE
        if (persist) prefs.edit().putBoolean(KEY_COLLAPSED, value).apply()
        overlayView?.post { clampIntoBounds(save = true) }
    }

    private fun hideTemporarily() {
        temporarilyHidden = true
        overlayView?.visibility = View.INVISIBLE
        mainHandler.removeCallbacks(hideRunnable)
        mainHandler.postDelayed(hideRunnable, HIDE_DURATION_MS)
    }

    private fun closeOverlayByUser() {
        removeOverlay()
        stopSelf()
    }

    private fun openApp() {
        try {
            val intent = Intent().setClassName(packageName, "com.sonicsphere.ui.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(intent)
        } catch (t: Throwable) {
            Log.w(TAG, "cannot open app", t)
        }
    }

    private fun clampIntoBounds(save: Boolean = false) {
        val p = params ?: return
        val v = overlayView ?: return
        val dm = resources.displayMetrics
        val w = if (v.width > 0) v.width else dp(300)
        val h = if (v.height > 0) v.height else dp(120)
        val maxX = (dm.widthPixels - w).coerceAtLeast(0)
        val maxY = (dm.heightPixels - h).coerceAtLeast(0)
        val nx = p.x.coerceIn(0, maxX)
        val ny = p.y.coerceIn(0, maxY)
        if (nx != p.x || ny != p.y) {
            p.x = nx
            p.y = ny
            try { wm.updateViewLayout(v, p) } catch (_: Throwable) {}
        }
        if (save) prefs.edit().putInt(KEY_X, p.x).putInt(KEY_Y, p.y).apply()
    }

    // ------------------------------------------------------------------ UI builders

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density

    private fun rounded(color: Int, radiusDp: Float, strokeColor: Int? = null, strokeDp: Float = 1f): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.RECTANGLE
        g.cornerRadius = dpf(radiusDp)
        g.setColor(color)
        if (strokeColor != null) g.setStroke(dpf(strokeDp).roundToInt().coerceAtLeast(1), strokeColor)
        return g
    }

    private fun oval(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        return g
    }

    private fun ripple(bg: GradientDrawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bg, null)

    private fun buttonBg(active: Boolean): GradientDrawable =
        if (active) rounded(COLOR_BTN_ACTIVE, 12f, COLOR_ACCENT, 1f)
        else rounded(COLOR_BTN, 12f, COLOR_BTN_STROKE, 1f)

    private fun makeButton(label: String, textSizeSp: Float = 12f, textColor: Int = COLOR_TEXT, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(textColor)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        tv.gravity = Gravity.CENTER
        tv.setSingleLine(true)
        tv.setPadding(dp(6), dp(8), dp(6), dp(8))
        tv.background = ripple(buttonBg(false))
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun makeChip(label: String, active: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = label
        tv.setTextColor(if (active) COLOR_ACCENT else COLOR_TEXT)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        tv.setSingleLine(true)
        tv.ellipsize = android.text.TextUtils.TruncateAt.END
        tv.maxWidth = dp(110)
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(10), dp(5), dp(10), dp(5))
        val bg = if (active) rounded(COLOR_CHIP_ACTIVE, 14f, COLOR_ACCENT, 1f) else rounded(COLOR_BTN, 14f, COLOR_BTN_STROKE, 1f)
        tv.background = ripple(bg)
        tv.setOnClickListener { onClick() }
        return tv
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlayView(): View {
        val root = FrameLayout(this)

        // ----- Compact bubble -----
        val bubble = FrameLayout(this)
        val bubbleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE60B0F1A.toInt())
            setStroke(dp(2), COLOR_ACCENT)
        }
        bubble.background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), bubbleBg, null)
        val letter = TextView(this).apply {
            text = "S"
            setTextColor(COLOR_ACCENT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        bubble.addView(letter, FrameLayout.LayoutParams(dp(50), dp(50), Gravity.CENTER))
        val dot = View(this).apply { background = oval(COLOR_SECONDARY) }
        bubble.addView(dot, FrameLayout.LayoutParams(dp(12), dp(12), Gravity.END or Gravity.BOTTOM).apply {
            marginEnd = dp(2)
            bottomMargin = dp(2)
        })
        bubble.contentDescription = getString(R.string.ow_overlay_bubble_desc)
        bubble.setOnClickListener { setCollapsed(false) }
        bubble.setOnTouchListener(dragListener { setCollapsed(false) })
        bubbleView = bubble
        dotView = dot

        // ----- Expanded panel -----
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(COLOR_PANEL, 22f, COLOR_ACCENT, 1f)
            layoutParams = FrameLayout.LayoutParams(dp(300), FrameLayout.LayoutParams.WRAP_CONTENT)
        }

        // Header (drag handle + close)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = getString(R.string.ow_overlay_title)
            setTextColor(COLOR_ACCENT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            contentDescription = getString(R.string.ow_overlay_close_desc)
            setTextColor(COLOR_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(2), dp(4), dp(2))
            setOnClickListener { closeOverlayByUser() }
        }
        header.addView(title)
        header.addView(closeBtn)
        header.setOnTouchListener(dragListener {})
        panel.addView(header)

        // Real state lines
        val status = TextView(this).apply {
            setTextColor(COLOR_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            text = getString(R.string.ow_overlay_status_paused)
        }
        val mode = TextView(this).apply {
            setTextColor(COLOR_TEXT)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(2), 0, dp(6))
        }
        panel.addView(status)
        panel.addView(mode)
        statusView = status
        modeView = mode

        // Spatial mode chips (3D/4D/8D/16D/360) — real hub.selectMode calls.
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        val modeLabels = listOf("3D", "4D", "8D", "16D", "360")
        val modeIds = listOf(
            com.sonicsphere.core.modes.ModeId.SPATIAL_3D,
            com.sonicsphere.core.modes.ModeId.MOTION_4D,
            com.sonicsphere.core.modes.ModeId.ORBIT_8D,
            com.sonicsphere.core.modes.ModeId.MULTILAYER_16D,
            com.sonicsphere.core.modes.ModeId.IMMERSIVE_360,
        )
        spatialModeBtns.clear()
        for ((i, label) in modeLabels.withIndex()) {
            val chip = makeChip(label, false) { hub.selectMode(modeIds[i]) }
            chip.textSize = 10f
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (i > 0) marginStart = dp(4)
            }
            modeRow.addView(chip, lp)
            spatialModeBtns.add(chip)
        }
        panel.addView(modeRow)

        // Global intensity (0..150 % -> hub masterIntensity 0..1.5)
        val intensityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iLabel = TextView(this).apply {
            text = getString(R.string.ow_overlay_intensity, 100)
            setTextColor(COLOR_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val bar = SeekBar(this).apply {
            max = 150
            progress = 100
            contentDescription = getString(R.string.ow_overlay_intensity_desc)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    iLabel.text = getString(R.string.ow_overlay_intensity, progress)
                    hub.setMasterIntensity(progress / 100f)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                    seekingIntensity = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    seekingIntensity = false
                }
            })
        }
        intensityRow.addView(iLabel)
        intensityRow.addView(bar)
        panel.addView(intensityRow)
        intensityLabel = iLabel
        intensityBar = bar

        // Quick controls
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        val bBypass = makeButton(getString(R.string.ow_overlay_bypass)) { hub.toggleBypass() }
        val bPlay = makeButton(getString(R.string.ow_overlay_play)) { hub.togglePlay() }
        val bMix = makeButton(getString(R.string.ow_overlay_mix)) {
            if (hub.state.value.automation == "MIX") hub.stopMix() else hub.startMix()
        }
        val bSmart = makeButton(getString(R.string.ow_overlay_smart)) {
            if (hub.state.value.automation == "SMART") hub.stopSmart() else hub.startSmart()
        }
        val btnLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        controls.addView(bBypass, LinearLayout.LayoutParams(btnLp))
        controls.addView(bPlay, LinearLayout.LayoutParams(btnLp))
        controls.addView(bMix, LinearLayout.LayoutParams(btnLp))
        controls.addView(bSmart, LinearLayout.LayoutParams(btnLp))
        panel.addView(controls)
        bypassBtn = bBypass
        playBtn = bPlay
        mixBtn = bMix
        smartBtn = bSmart

        // Favourite profiles
        val favs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(4))
        }
        panel.addView(favs)
        favsContainer = favs

        // Bottom row
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, 0)
        }
        val bReduce = makeButton(getString(R.string.ow_overlay_reduce), 11f, COLOR_SECONDARY) { setCollapsed(true) }
        val bHide = makeButton(getString(R.string.ow_overlay_hide_minute), 11f, COLOR_SECONDARY) { hideTemporarily() }
        val bOpen = makeButton(getString(R.string.ow_overlay_open_app), 11f, COLOR_ACCENT) { openApp() }
        bottom.addView(bReduce, LinearLayout.LayoutParams(btnLp))
        bottom.addView(bHide, LinearLayout.LayoutParams(btnLp))
        bottom.addView(bOpen, LinearLayout.LayoutParams(btnLp))
        panel.addView(bottom)
        panelView = panel

        root.addView(bubble)
        root.addView(panel)
        return root
    }

    // ------------------------------------------------------------------ drag handling

    @SuppressLint("ClickableViewAccessibility")
    private fun dragListener(onTap: () -> Unit): View.OnTouchListener {
        return View.OnTouchListener { v, ev ->
            val p = params ?: return@OnTouchListener false
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragInitialX = p.x
                    dragInitialY = p.y
                    dragDownRawX = ev.rawX
                    dragDownRawY = ev.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.rawX - dragDownRawX
                    val dy = ev.rawY - dragDownRawY
                    if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                    if (dragging) {
                        val dm = resources.displayMetrics
                        val view = overlayView
                        val w = if (view != null && view.width > 0) view.width else dp(300)
                        val h = if (view != null && view.height > 0) view.height else dp(120)
                        p.x = (dragInitialX + dx.roundToInt()).coerceIn(0, (dm.widthPixels - w).coerceAtLeast(0))
                        p.y = (dragInitialY + dy.roundToInt()).coerceIn(0, (dm.heightPixels - h).coerceAtLeast(0))
                        val root = overlayView
                        if (root != null) {
                            try { wm.updateViewLayout(root, p) } catch (_: Throwable) {}
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        clampIntoBounds(save = true)
                    } else {
                        onTap()
                    }
                    dragging = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        clampIntoBounds(save = true)
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
    }

    // ------------------------------------------------------------------ state rendering

    private fun updateUi(state: HubState) {
        if (overlayView == null) return

        // Status line: never claim processing when nothing is playing.
        val statusText = if (state.playing) {
            getString(R.string.ow_overlay_status_playing, state.sourceKind.label)
        } else {
            getString(R.string.ow_overlay_status_paused)
        }
        val statusKey = "$statusText|${state.playing}|${state.bypass}"
        if (statusKey != lastStatusKey) {
            lastStatusKey = statusKey
            statusView?.text = statusText
            statusView?.setTextColor(if (state.playing) COLOR_SUCCESS else COLOR_SECONDARY)
        }

        // Mode line. Under MIX/SMART the automation label stays visible and the base spatial
        // mode selected by the chips is shown next to it.
        val modeText = if (state.bypass) {
            getString(R.string.ow_overlay_bypass_line)
        } else if (state.automation != "NONE") {
            getString(R.string.ow_overlay_mode_automation, state.activeModeName, com.sonicsphere.core.modes.Modes.spec(state.activeMode).name)
        } else {
            getString(R.string.ow_overlay_mode, state.activeModeName)
        }
        val modeKey = "$modeText|${state.bypass}"
        if (modeKey != lastModeKey) {
            lastModeKey = modeKey
            modeView?.text = modeText
            modeView?.setTextColor(if (state.bypass) COLOR_WARNING else COLOR_TEXT)
        }

        // Buttons.
        val mixOn = state.automation == "MIX"
        val smartOn = state.automation == "SMART"
        val buttonsKey = "${state.bypass}|${state.playing}|$mixOn|$smartOn"
        if (buttonsKey != lastButtonsKey) {
            lastButtonsKey = buttonsKey
            bypassBtn?.let {
                it.text = getString(if (state.bypass) R.string.ow_overlay_bypass_on else R.string.ow_overlay_bypass)
                it.background = ripple(buttonBg(state.bypass))
                it.setTextColor(if (state.bypass) COLOR_ACCENT else COLOR_TEXT)
            }
            playBtn?.let {
                it.text = getString(if (state.playing) R.string.ow_overlay_pause else R.string.ow_overlay_play)
                it.background = ripple(buttonBg(state.playing))
                it.setTextColor(if (state.playing) COLOR_ACCENT else COLOR_TEXT)
            }
            mixBtn?.let {
                it.text = getString(if (mixOn) R.string.ow_overlay_mix_on else R.string.ow_overlay_mix)
                it.background = ripple(buttonBg(mixOn))
                it.setTextColor(if (mixOn) COLOR_ACCENT else COLOR_TEXT)
            }
            smartBtn?.let {
                it.text = getString(if (smartOn) R.string.ow_overlay_smart_on else R.string.ow_overlay_smart)
                it.background = ripple(buttonBg(smartOn))
                it.setTextColor(if (smartOn) COLOR_ACCENT else COLOR_TEXT)
            }
        }

        // Spatial mode chip highlight.
        val modeChipKey = "${state.activeMode}|${state.bypass}"
        if (modeChipKey != lastModeChipKey) {
            lastModeChipKey = modeChipKey
            for ((i, chip) in spatialModeBtns.withIndex()) {
                // The chips show the base spatial mode, which stays selected while MIX/SMART runs.
                val active = state.activeMode == com.sonicsphere.core.engine.QuickControls.SPATIAL_CYCLE.getOrNull(i)
                chip.setTextColor(if (active) COLOR_ACCENT else COLOR_TEXT)
                val bg = if (active) rounded(COLOR_CHIP_ACTIVE, 14f, COLOR_ACCENT, 1f) else rounded(COLOR_BTN, 14f, COLOR_BTN_STROKE, 1f)
                chip.background = ripple(bg)
            }
        }

        // State dot on the bubble.
        val dotColor = when {
            state.bypass -> COLOR_WARNING
            state.playing -> COLOR_SUCCESS
            else -> COLOR_SECONDARY
        }
        if (dotColor != lastDotColor) {
            lastDotColor = dotColor
            dotView?.background = oval(dotColor)
        }

        // Intensity slider (ignored while the user is dragging it).
        val progress = (state.masterIntensity * 100f).roundToInt().coerceIn(0, 150)
        if (!seekingIntensity && progress != lastIntensityProgress) {
            lastIntensityProgress = progress
            intensityBar?.progress = progress
            intensityLabel?.text = getString(R.string.ow_overlay_intensity, progress)
        }

        // Favourites highlight may depend on the active profile.
        renderFavorites(hub.profiles.value, state.activeProfileId)
    }

    private fun renderFavorites(profiles: List<Profile>, activeProfileId: String?) {
        val container = favsContainer ?: return
        val favorites = profiles.filter { it.favorite }.take(4)
        val key = activeProfileId + "|" + favorites.joinToString("|") { "${it.id}:${it.name}" }
        if (key == lastFavKey) return
        lastFavKey = key
        container.removeAllViews()
        if (favorites.isEmpty()) {
            val hint = TextView(this).apply {
                text = getString(R.string.ow_overlay_favs_empty)
                setTextColor(COLOR_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setSingleLine(true)
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            container.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            return
        }
        for ((index, profile) in favorites.withIndex()) {
            val chip = makeChip(profile.name, profile.id == activeProfileId) { hub.applyProfile(profile) }
            chip.contentDescription = getString(R.string.ow_overlay_fav_desc, profile.name)
            container.addView(chip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (index > 0) marginStart = dp(6)
            })
        }
    }
}
