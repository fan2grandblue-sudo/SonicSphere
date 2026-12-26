package com.sonicsphere.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import com.sonicsphere.R
import com.sonicsphere.service.EngineHub
import com.sonicsphere.service.HubState
import kotlin.math.roundToInt

/** Action constants and helpers shared by the compact and the expanded widgets. */
object WidgetActions {
    const val ACTION_TOGGLE_PLAY = "com.sonicsphere.action.WIDGET_TOGGLE_PLAY"
    const val ACTION_TOGGLE_BYPASS = "com.sonicsphere.action.WIDGET_TOGGLE_BYPASS"
    const val ACTION_MIX = "com.sonicsphere.action.WIDGET_MIX"
    const val ACTION_SMART = "com.sonicsphere.action.WIDGET_SMART"
    const val ACTION_APPLY_FAVORITE = "com.sonicsphere.action.WIDGET_APPLY_FAVORITE"
    const val ACTION_CYCLE_MODE = "com.sonicsphere.action.WIDGET_CYCLE_MODE"
    const val ACTION_INTENSITY_UP = "com.sonicsphere.action.WIDGET_INTENSITY_UP"
    const val ACTION_INTENSITY_DOWN = "com.sonicsphere.action.WIDGET_INTENSITY_DOWN"
    const val EXTRA_PROFILE_ID = "profile_id"

    /** Sent by EngineHub (debounced) and by the system to refresh widgets. */
    const val ACTION_REFRESH = "com.sonicsphere.action.REFRESH_WIDGETS"
}

/** Gate that keeps non-interactive refreshes below Android's widget update rate limits. */
internal object WidgetRefreshGate {
    private const val MIN_INTERVAL_MS = 2_000L
    private var lastPassiveRefresh = 0L

    @Synchronized
    fun allow(nowMs: Long): Boolean {
        if (lastPassiveRefresh != 0L && nowMs - lastPassiveRefresh < MIN_INTERVAL_MS) return false
        lastPassiveRefresh = nowMs
        return true
    }
}

/**
 * Builds widget RemoteViews from the real [EngineHub] state.
 *
 * If the process was cold and the hub reports that nothing is playing, the
 * widget explicitly shows "En pause — aucun flux traité" instead of pretending
 * that audio is processed.
 */
internal object WidgetRenderer {

    private const val REQ_COMPACT = 100
    private const val REQ_WIDE = 200
    private const val REQ_OPEN = 300

    fun hubOrNull(context: Context): EngineHub? {
        return try {
            if (!EngineHub.isInitialised()) EngineHub.init(context.applicationContext)
            EngineHub.get()
        } catch (t: Throwable) {
            null
        }
    }

    fun build(context: Context, wide: Boolean): RemoteViews {
        val hub = hubOrNull(context)
        val state: HubState = hub?.state?.value ?: HubState()
        val favorites = hub?.profiles?.value?.filter { it.favorite }?.take(3) ?: emptyList()

        val providerClass: Class<*> = if (wide) SonicWidgetWideProvider::class.java else SonicWidgetProvider::class.java
        val reqBase = if (wide) REQ_WIDE else REQ_COMPACT

        val views = RemoteViews(context.packageName, if (wide) R.layout.widget_wide else R.layout.widget_compact)

        val cPrimary = context.getColor(R.color.text_primary)
        val cSecondary = context.getColor(R.color.text_secondary)
        val cAccent = context.getColor(R.color.electric_blue)
        val cWarning = context.getColor(R.color.warning)
        val cSuccess = context.getColor(R.color.success)

        val playing = state.playing
        val bypass = state.bypass
        val mixOn = state.automation == "MIX"
        val smartOn = state.automation == "SMART"

        // ---- Real status lines ------------------------------------------------
        val statusText: String = when {
            !playing -> context.getString(R.string.ow_widget_status_paused)
            bypass -> context.getString(R.string.ow_widget_bypass_status)
            state.musicPlaying -> context.getString(
                R.string.ow_widget_status_playing_music,
                state.musicTitle.ifBlank { context.getString(R.string.ow_widget_music_fallback) },
            )
            else -> context.getString(R.string.ow_widget_status_playing, state.sourceKind.label)
        }
        val statusColor: Int = when {
            !playing -> cSecondary
            bypass -> cWarning
            else -> cSuccess
        }
        val modeText: String = if (bypass) {
            context.getString(R.string.ow_widget_bypass_mode)
        } else if (state.automation != "NONE") {
            // Automation stays visible; the base spatial mode chosen with MODE is shown next to it.
            context.getString(R.string.ow_widget_mode_automation, state.activeModeName, com.sonicsphere.core.modes.Modes.spec(state.activeMode).name)
        } else {
            context.getString(R.string.ow_widget_mode, state.activeModeName)
        }

        // ---- Open-app intent ---------------------------------------------------
        val openIntent = Intent()
            .setClassName(context.packageName, "com.sonicsphere.ui.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openPi = PendingIntent.getActivity(
            context, REQ_OPEN + if (wide) 1 else 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
        views.setTextViewText(R.id.widget_status, statusText)
        views.setTextColor(R.id.widget_status, statusColor)
        views.setOnClickPendingIntent(R.id.widget_root, openPi)

        if (!wide) {
            // ---------------- Compact widget (2x1) ------------------------------
            views.setImageViewResource(R.id.widget_btn_play, if (playing) R.drawable.widget_ic_pause else R.drawable.widget_ic_play)
            views.setContentDescription(
                R.id.widget_btn_play,
                context.getString(if (playing) R.string.ow_widget_pause_desc else R.string.ow_widget_play_desc),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play,
                broadcastPi(context, providerClass, WidgetActions.ACTION_TOGGLE_PLAY, reqBase + 1),
            )

            views.setImageViewResource(
                R.id.widget_btn_bypass,
                if (bypass) R.drawable.widget_ic_bypass_on else R.drawable.widget_ic_bypass,
            )
            views.setInt(
                R.id.widget_btn_bypass, "setBackgroundResource",
                if (bypass) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_button,
            )
            views.setContentDescription(
                R.id.widget_btn_bypass,
                context.getString(if (bypass) R.string.ow_widget_bypass_off_desc else R.string.ow_widget_bypass_desc),
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_bypass,
                broadcastPi(context, providerClass, WidgetActions.ACTION_TOGGLE_BYPASS, reqBase + 2),
            )
        } else {
            // ---------------- Expanded widget (4x2) ------------------------------
            views.setTextViewText(R.id.widget_mode, modeText)
            views.setTextColor(R.id.widget_mode, if (bypass) cWarning else cPrimary)
            views.setOnClickPendingIntent(R.id.widget_btn_open, openPi)
            views.setContentDescription(R.id.widget_btn_open, context.getString(R.string.ow_widget_open_desc))

            // Play / pause
            views.setTextViewText(R.id.widget_btn_play, context.getString(if (playing) R.string.ow_widget_pause else R.string.ow_widget_play))
            views.setTextColor(R.id.widget_btn_play, if (playing) cAccent else cPrimary)
            views.setInt(R.id.widget_btn_play, "setBackgroundResource", if (playing) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_chip)
            views.setContentDescription(R.id.widget_btn_play, context.getString(if (playing) R.string.ow_widget_pause_desc else R.string.ow_widget_play_desc))
            views.setOnClickPendingIntent(R.id.widget_btn_play, broadcastPi(context, providerClass, WidgetActions.ACTION_TOGGLE_PLAY, reqBase + 1))

            // Bypass
            views.setTextViewText(R.id.widget_btn_bypass, context.getString(if (bypass) R.string.ow_widget_bypass_on else R.string.ow_widget_bypass))
            views.setTextColor(R.id.widget_btn_bypass, if (bypass) cAccent else cPrimary)
            views.setInt(R.id.widget_btn_bypass, "setBackgroundResource", if (bypass) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_chip)
            views.setContentDescription(R.id.widget_btn_bypass, context.getString(if (bypass) R.string.ow_widget_bypass_off_desc else R.string.ow_widget_bypass_desc))
            views.setOnClickPendingIntent(R.id.widget_btn_bypass, broadcastPi(context, providerClass, WidgetActions.ACTION_TOGGLE_BYPASS, reqBase + 2))

            // MIX
            views.setTextViewText(R.id.widget_btn_mix, context.getString(if (mixOn) R.string.ow_widget_mix_on else R.string.ow_widget_mix))
            views.setTextColor(R.id.widget_btn_mix, if (mixOn) cAccent else cPrimary)
            views.setInt(R.id.widget_btn_mix, "setBackgroundResource", if (mixOn) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_chip)
            views.setContentDescription(R.id.widget_btn_mix, context.getString(R.string.ow_widget_mix_desc))
            views.setOnClickPendingIntent(R.id.widget_btn_mix, broadcastPi(context, providerClass, WidgetActions.ACTION_MIX, reqBase + 3))

            // SMART
            views.setTextViewText(R.id.widget_btn_smart, context.getString(if (smartOn) R.string.ow_widget_smart_on else R.string.ow_widget_smart))
            views.setTextColor(R.id.widget_btn_smart, if (smartOn) cAccent else cPrimary)
            views.setInt(R.id.widget_btn_smart, "setBackgroundResource", if (smartOn) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_chip)
            views.setContentDescription(R.id.widget_btn_smart, context.getString(R.string.ow_widget_smart_desc))
            views.setOnClickPendingIntent(R.id.widget_btn_smart, broadcastPi(context, providerClass, WidgetActions.ACTION_SMART, reqBase + 4))

            // Mode cycle (3D -> 4D -> 8D -> 16D -> 360 -> 3D)
            views.setTextViewText(R.id.widget_btn_mode, context.getString(R.string.ow_widget_mode_cycle))
            views.setTextColor(R.id.widget_btn_mode, cPrimary)
            views.setInt(R.id.widget_btn_mode, "setBackgroundResource", R.drawable.widget_bg_chip)
            views.setContentDescription(R.id.widget_btn_mode, context.getString(R.string.ow_widget_mode_cycle_desc))
            views.setOnClickPendingIntent(R.id.widget_btn_mode, broadcastPi(context, providerClass, WidgetActions.ACTION_CYCLE_MODE, reqBase + 5))

            // Intensity +/-
            views.setOnClickPendingIntent(R.id.widget_btn_intensity_down, broadcastPi(context, providerClass, WidgetActions.ACTION_INTENSITY_DOWN, reqBase + 6))
            views.setOnClickPendingIntent(R.id.widget_btn_intensity_up, broadcastPi(context, providerClass, WidgetActions.ACTION_INTENSITY_UP, reqBase + 7))

            // Global intensity display only (the safe range 0..150 % is read from the hub).
            views.setProgressBar(R.id.widget_intensity, 150, (state.masterIntensity * 100f).roundToInt().coerceIn(0, 150), false)

            // Favourite profiles
            views.removeAllViews(R.id.widget_favs_container)
            if (favorites.isEmpty()) {
                val hint = RemoteViews(context.packageName, R.layout.widget_fav_chip)
                hint.setTextViewText(R.id.widget_fav_chip, context.getString(R.string.ow_widget_favs_empty))
                hint.setTextColor(R.id.widget_fav_chip, cSecondary)
                views.addView(R.id.widget_favs_container, hint)
            } else {
                for ((index, profile) in favorites.withIndex()) {
                    val active = profile.id == state.activeProfileId
                    val chip = RemoteViews(context.packageName, R.layout.widget_fav_chip)
                    chip.setTextViewText(R.id.widget_fav_chip, profile.name)
                    chip.setTextColor(R.id.widget_fav_chip, if (active) cAccent else cPrimary)
                    chip.setInt(
                        R.id.widget_fav_chip, "setBackgroundResource",
                        if (active) R.drawable.widget_bg_chip_active else R.drawable.widget_bg_chip,
                    )
                    chip.setContentDescription(R.id.widget_fav_chip, context.getString(R.string.ow_widget_fav_desc, profile.name))
                    chip.setOnClickPendingIntent(
                        R.id.widget_fav_chip,
                        broadcastPi(context, providerClass, WidgetActions.ACTION_APPLY_FAVORITE, reqBase + 50 + index, profile.id),
                    )
                    views.addView(R.id.widget_favs_container, chip)
                }
            }
        }
        return views
    }

    private fun broadcastPi(
        context: Context,
        providerClass: Class<*>,
        action: String,
        requestCode: Int,
        profileId: String? = null,
    ): PendingIntent {
        val intent = Intent(context, providerClass).setAction(action)
        if (profileId != null) intent.putExtra(WidgetActions.EXTRA_PROFILE_ID, profileId)
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** Applies a widget button action to the real hub. */
    fun handleAction(context: Context, intent: Intent) {
        val hub = hubOrNull(context) ?: return
        when (intent.action) {
            WidgetActions.ACTION_TOGGLE_PLAY -> hub.togglePlay()
            WidgetActions.ACTION_TOGGLE_BYPASS -> hub.toggleBypass()
            WidgetActions.ACTION_CYCLE_MODE -> hub.selectMode(com.sonicsphere.core.engine.QuickControls.nextSpatialMode(hub.state.value.activeMode))
            WidgetActions.ACTION_INTENSITY_UP -> hub.setMasterIntensity(com.sonicsphere.core.engine.QuickControls.stepIntensity(hub.state.value.masterIntensity, com.sonicsphere.core.engine.QuickControls.INTENSITY_STEP))
            WidgetActions.ACTION_INTENSITY_DOWN -> hub.setMasterIntensity(com.sonicsphere.core.engine.QuickControls.stepIntensity(hub.state.value.masterIntensity, -com.sonicsphere.core.engine.QuickControls.INTENSITY_STEP))
            WidgetActions.ACTION_MIX -> if (hub.state.value.automation == "MIX") hub.stopMix() else hub.startMix()
            WidgetActions.ACTION_SMART -> if (hub.state.value.automation == "SMART") hub.stopSmart() else hub.startSmart()
            WidgetActions.ACTION_APPLY_FAVORITE -> {
                val id = intent.getStringExtra(WidgetActions.EXTRA_PROFILE_ID) ?: return
                val profile = hub.profileStore.byId(id) ?: return
                hub.applyProfile(profile)
            }
        }
    }

    /** Refreshes every instance of both providers with the latest real state. */
    fun updateAll(context: Context) {
        val mgr = try { AppWidgetManager.getInstance(context) } catch (t: Throwable) { null } ?: return
        val compactIds = safeIds(mgr, context, SonicWidgetProvider::class.java)
        if (compactIds.isNotEmpty()) {
            val views = build(context, wide = false)
            for (id in compactIds) mgr.updateAppWidget(id, views)
        }
        val wideIds = safeIds(mgr, context, SonicWidgetWideProvider::class.java)
        if (wideIds.isNotEmpty()) {
            val views = build(context, wide = true)
            for (id in wideIds) mgr.updateAppWidget(id, views)
        }
    }

    private fun safeIds(mgr: AppWidgetManager, context: Context, cls: Class<*>): IntArray {
        return try {
            mgr.getAppWidgetIds(ComponentName(context, cls)) ?: IntArray(0)
        } catch (t: Throwable) {
            IntArray(0)
        }
    }
}

/**
 * Common implementation for both widgets. Interactive button actions refresh
 * immediately and once more after a short delay so the new hub state is shown
 * as soon as the control thread has applied it.
 */
abstract class SonicWidgetProviderBase : AppWidgetProvider() {

    protected abstract val wide: Boolean

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val views = WidgetRenderer.build(context, wide)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            WidgetActions.ACTION_TOGGLE_PLAY,
            WidgetActions.ACTION_TOGGLE_BYPASS,
            WidgetActions.ACTION_CYCLE_MODE,
            WidgetActions.ACTION_INTENSITY_UP,
            WidgetActions.ACTION_INTENSITY_DOWN,
            WidgetActions.ACTION_MIX,
            WidgetActions.ACTION_SMART,
            WidgetActions.ACTION_APPLY_FAVORITE -> {
                // The hub applies the action on its control thread: one refresh shortly after is enough.
                val pending = goAsync()
                try {
                    WidgetRenderer.handleAction(context, intent)
                } catch (t: Throwable) {
                    // Never crash the launcher process because of a widget click.
                }
                Handler(Looper.getMainLooper()).postDelayed({
                    try {
                        WidgetRenderer.updateAll(context)
                    } catch (_: Throwable) {
                    } finally {
                        try { pending.finish() } catch (_: Throwable) {}
                    }
                }, 300L)
            }
            WidgetActions.ACTION_REFRESH -> {
                if (WidgetRefreshGate.allow(System.currentTimeMillis())) {
                    try { WidgetRenderer.updateAll(context) } catch (_: Throwable) {}
                }
            }
            else -> super.onReceive(context, intent)
        }
    }
}

/** Compact 2x1 widget: logo, real status, play/pause and bypass. */
class SonicWidgetProvider : SonicWidgetProviderBase() {
    override val wide: Boolean get() = false
}

/** Expanded 4x2 widget: status, mode, MIX/SMART, favourites and global intensity. */
class SonicWidgetWideProvider : SonicWidgetProviderBase() {
    override val wide: Boolean get() = true
}
