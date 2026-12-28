package com.sonicsphere.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.View
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Real WebView rendering test of the dedicated SMART tab ("SMART IMMERSIVE 2.0" section and
 * v0.21 panels) shown inside the app's Plasma WebView, run on the API 35 emulator.
 * v0.21: loads smart.html (the panel left the Modes tab). It renders at a Pixel-6a-like
 * 360×720 dp viewport (1080×2160 px, density 3),
 * injects the real bridge.js, applies real-shaped state pushes, clicks the cards and button,
 * checks the captured native posts and saves rendered PNG captures.
 */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@RunWith(AndroidJUnit4::class)
class ImmersiveWebViewInstrumentedTest {
    private val posts = Collections.synchronizedList(mutableListOf<String>())

    inner class Bridge {
        @JavascriptInterface fun post(kind: String, arg: String?) { posts.add(kind + "|" + (arg ?: "")) }
        @JavascriptInterface fun ready(info: String?) {}
        @JavascriptInterface fun nav(page: String?) {}
        @JavascriptInterface fun back() {}
        @JavascriptInterface fun music(action: String?, arg: String?) {}
        @JavascriptInterface fun tools(action: String?, arg: String?) {}
    }

    private fun evalJs(webView: WebView, js: String, timeoutSec: Long = 8): String? {
        val latch = CountDownLatch(1)
        var raw: String? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            webView.evaluateJavascript(js) { value -> raw = value; latch.countDown() }
        }
        assertTrue("JS evaluation timed out: $js", latch.await(timeoutSec, TimeUnit.SECONDS))
        val r = raw ?: return null
        if (r == "null" || r == "undefined") return null
        val parsed = JSONTokener(r).nextValue()
        return if (parsed is String) parsed else parsed.toString()
    }

    private fun waitUntil(what: String, timeoutMs: Long = 5000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(25) }
        assertTrue("Timed out waiting for: $what", cond())
    }

    private fun capture(webView: WebView, ctx: Context, name: String) {
        // Let WebView commit and rasterise the fresh DOM state before reading its pixels.
        InstrumentationRegistry.getInstrumentation().runOnMainSync { webView.invalidate(); webView.requestLayout() }
        Thread.sleep(600)
        val latch = CountDownLatch(1)
        var bmp: Bitmap? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            webView.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2160, View.MeasureSpec.EXACTLY),
            )
            webView.layout(0, 0, 1080, 2160)
            val b = Bitmap.createBitmap(1080, 2160, Bitmap.Config.ARGB_8888)
            webView.draw(Canvas(b))
            bmp = b
            latch.countDown()
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS))
        bmp?.let { saveScreenshotPng(ctx, it, name) }
    }

    private fun state(
        automation: String = "NONE", enabled: Boolean = false, selected: String = "DIRECTOR",
        applied: String = "", engineStyle: String = "", busEnabled: Boolean = false,
        busActive: Boolean = false, appliedToAudio: Boolean = false, noOp: Boolean = false,
        phase: String = "", source: String = "Mode local de secours (analyse DSP légère)",
        confidence: Double = 0.66, fallback: Boolean = true,
        renderedTextures: String = "", renderedEvent: String = "",
        character: String = "Épique", scene: String = "Ouverture cinématographique",
        rest: Boolean = false, sphereSelected: String = "Éclat épique", sphereRendered: String = "Éclat épique",
    ): String = JSONObject().apply {
        put("page", "smart")
        put("automation", automation)
        put("accent", "cyan")
        put("smartPersonality", "BALANCED")
        put("modes", org.json.JSONArray())
        put("layers", org.json.JSONArray())
        put("smartAtmoEnabled", enabled)
        put("smartAtmoSelectedStyle", selected)
        put("smartAtmoAppliedStyle", applied)
        put("smartAtmoEngineStyle", engineStyle)
        put("smartAtmoRequestedActive", enabled && automation == "SMART")
        put("smartAtmoBusEnabled", busEnabled)
        put("smartAtmoBusActive", busActive)
        put("smartAtmoAppliedToAudio", appliedToAudio)
        put("smartAtmoNoOp", noOp)
        put("smartAtmoPhase", phase)
        put("smartAtmoSection", "CHORUS")
        put("smartAtmoSource", source)
        put("smartAtmoConfidence", confidence)
        put("smartAtmoFallback", fallback)
        put("smartAtmoDetectedEvent", "Refrain")
        put("smartAtmoSelectedEvent", renderedEvent)
        put("smartAtmoRenderedEvent", renderedEvent)
        put("smartAtmoSelectedTextures", renderedTextures)
        put("smartAtmoRenderedTextures", renderedTextures)
        put("smartAtmoRequestedGains", "Cordes de tension 0.140 · Chœur lointain 0.110")
        put("smartAtmoRenderedGains", "Cordes de tension 0.138 · Chœur lointain 0.108")
        put("smartAtmoBedRmsDb", if (busActive) -27.5 else -120.0)
        put("smartAtmoBedPeak", if (busActive) 0.08 else 0.0)
        put("smartAtmoMusicPeak", 0.70)
        put("smartAtmoOutputPeak", 0.79)
        put("smartAtmoHeadroomDb", 1.9)
        put("smartAtmoLimiterActivityPct", 0.0)
        put("smartAtmoLimiterGrDb", 0.0)
        put("smartAtmoDuckDb", -0.4)
        put("smartAtmoEventsPlayed", 1)
        put("smartAtmoEventsCompleted", 1)
        put("smartAtmoActiveBlocks", if (busActive) 420 else 0)
        put("smartAtmoLastActivityAgeMs", if (busActive) 18 else -1)
        // v0.21 fields
        put("smartAtmoCharacter", character)
        put("smartAtmoCharacterConfidence", 0.62)
        put("smartAtmoCharacterReason", "Passage épique estimé (énergie 78 %, dynamique 61 %, percussion 54 %)")
        put("smartAtmoScene", scene)
        put("smartAtmoSceneRemainingSec", 18)
        put("smartAtmoRest", rest)
        put("smartAtmoRestRemainingSec", if (rest) 22 else 0)
        put("smartAtmoSphereSelected", sphereSelected)
        put("smartAtmoSphereRendered", if (busActive) sphereRendered else "")
        put("smartAtmoSpheresPlayed", if (busActive) 2 else 0)
        put("smartAtmoSpheresCompleted", if (busActive) 1 else 0)
    }.toString()

    @Test
    fun smartPageRendersImmersive2AtTopAndPostsSeparateSelectionAndActivation() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val bridgeJs = ctx.assets.open("plasma/bridge.js").bufferedReader().use { it.readText() }
        var webView: WebView? = null
        val loaded = CountDownLatch(1)
        instr.runOnMainSync {
            val w = WebView(ctx)
            w.settings.javaScriptEnabled = true
            w.settings.allowFileAccess = true
            w.settings.allowContentAccess = true
            w.addJavascriptInterface(Bridge(), "SonicBridge")
            w.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    Log.w("WVDEBUG", m.message() + " @" + m.sourceId() + ":" + m.lineNumber())
                    return true
                }
            }
            w.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) { loaded.countDown() }
            }
            w.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2160, View.MeasureSpec.EXACTLY),
            )
            w.layout(0, 0, 1080, 2160)
            webView = w
            w.loadUrl("file:///android_asset/plasma/smart.html")
        }
        assertTrue("smart.html loaded", loaded.await(20, TimeUnit.SECONDS))
        val w = webView!!
        // Inject the real bridge bundled in the APK, exactly like PlasmaScreen does after page load.
        val injected = CountDownLatch(1)
        instr.runOnMainSync { w.evaluateJavascript(bridgeJs) { injected.countDown() } }
        assertTrue("bridge.js injected", injected.await(10, TimeUnit.SECONDS))
        waitUntil("smart page DOM ready") { evalJs(w, "!!document.getElementById('smart-root')") == "true" }
        Log.i("WVDEBUG", "sonic=" + evalJs(w, "typeof window.Sonic") + " main=" + evalJs(w, "!!document.querySelector('main')") +
            " list=" + evalJs(w, "!!document.getElementById('smart-list')") + " panel0=" + evalJs(w, "!!document.getElementById('sonic-immersive2-panel')") +
            " nb=" + evalJs(w, "typeof window.SonicBridge") + " bodyLen=" + evalJs(w, "String(document.body.innerHTML.length)"))
        // 1. First state push builds the Modes extras, including the Immersive 2.0 panel.
        evalJs(w, "window.Sonic.applyState(" + JSONObject.quote(state()) + ")")
        runCatching {
            waitUntil("panel created", timeoutMs = 2500) { evalJs(w, "!!document.getElementById('sonic-immersive2-panel')") == "true" }
        }.onFailure {
            Log.e("WVDEBUG", "panel missing: sonic=" + evalJs(w, "typeof window.Sonic") +
                " smartRoot=" + evalJs(w, "!!document.getElementById('smart-root')") +
                " panel=" + evalJs(w, "!!document.getElementById('sonic-immersive2-panel')") +
                " auto=" + evalJs(w, "!!document.getElementById('sonic-automation-panel')") +
                " smartList=" + evalJs(w, "!!document.getElementById('smart-list')"))
            throw it
        }

        // Mandatory section is the first child of <main> (top of the SMART/Modes screen).
        assertEquals("sonic-immersive2-panel", evalJs(w, "document.querySelector('main').firstElementChild.id"))

        // 2. Initial honest state: stopped, DIRECTOR selected but not applied.
        waitUntil("initial banner rendered") {
            (evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: "").contains("SMART est arrêté")
        }
        val vpW = (evalJs(w, "String(window.innerWidth)") ?: "0").toDouble()
        val vpH = (evalJs(w, "String(window.innerHeight)") ?: "0").toDouble()
        assertTrue("viewport at least Pixel-6a-like width (${vpW} dp)", vpW >= 360.0)
        assertTrue("viewport at least 720 dp tall (${vpH} dp)", vpH >= 720.0)
        val layoutJson = JSONObject(evalJs(w, """
            JSON.stringify((function(){
              var out={}; var ids=['DIRECTOR','CINEMATIC','DREAMSCAPE'];
              for (var i=0;i<ids.length;i++){
                var el=document.getElementById('sonic-imm-card-'+ids[i]);
                var r=el.getBoundingClientRect();
                out[ids[i]]={top:r.top,bottom:r.bottom,width:r.width,height:r.height,text:el.innerText,checked:el.getAttribute('aria-checked'),role:el.getAttribute('role')};
              }
              var b=document.getElementById('sonic-imm-toggle').getBoundingClientRect();
              out.button={top:b.top,bottom:b.bottom,height:b.height,width:b.width,text:document.getElementById('sonic-imm-toggle').textContent};
              out.banner=document.getElementById('sonic-imm-banner').textContent;
              out.vh=window.innerHeight;
              return out;
            })())
        """)!!)
        val expected = mapOf(
            "DIRECTOR" to "Enrichissement subtil et naturel. Préservation maximale du morceau.",
            "CINEMATIC" to "Profondeur, ampleur, tension musicale et accents cinématographiques.",
            "DREAMSCAPE" to "Atmosphère aérienne, onirique et spatialisée.",
        )
        for ((id, desc) in expected) {
            val card = layoutJson.getJSONObject(id)
            assertTrue("$id card has the imposed name", card.getString("text").contains(id))
            assertTrue("$id card has the imposed description", card.getString("text").contains(desc))
            assertEquals("$id role radio", "radio", card.getString("role"))
            assertEquals("$id selected only for DIRECTOR", if (id == "DIRECTOR") "true" else "false", card.getString("checked"))
            assertTrue("$id card touch height >= 88 px (${card.getDouble("height")})", card.getDouble("height") >= 88.0)
            assertTrue("$id card readable width >= 300 px (${card.getDouble("width")})", card.getDouble("width") >= 300.0)
            assertTrue("$id card visible without scroll (bottom=${card.getDouble("bottom")}, vh=${layoutJson.getDouble("vh")})", card.getDouble("bottom") <= layoutJson.getDouble("vh"))
        }
        val btn = layoutJson.getJSONObject("button")
        assertTrue("activation button height >= 48 px (${btn.getDouble("height")})", btn.getDouble("height") >= 48.0)
        assertTrue("activation button visible without scroll (bottom=${btn.getDouble("bottom")}, vh=${layoutJson.getDouble("vh")})", btn.getDouble("bottom") <= layoutJson.getDouble("vh"))
        assertEquals("DÉMARRER SMART + ACTIVER L'IMMERSIVE", btn.getString("text"))
        val initialBanner = layoutJson.getString("banner")
        assertTrue("stopped banner explains activation is required: $initialBanner", initialBanner.contains("SMART est arrêté") && initialBanner.contains("Style sélectionné : DIRECTOR") && initialBanner.contains("activez SMART Immersive"))
        capture(w, ctx, "smart_immersive_webview_stopped.png")

        // 3. Clicking a card only selects: immediate optimistic visual state, only 'smartStyle' posted.
        val postedBefore = posts.size
        evalJs(w, "document.getElementById('sonic-imm-card-CINEMATIC').click()")
        waitUntil("smartStyle post received") { posts.drop(postedBefore).any { it == "smartStyle|CINEMATIC" } }
        assertTrue("no hidden activation on style click: $posts", posts.drop(postedBefore).none { it.startsWith("smart|") || it.startsWith("smartImmersive|") })
        assertEquals("true", evalJs(w, "document.getElementById('sonic-imm-card-CINEMATIC').getAttribute('aria-checked')"))
        assertEquals("false", evalJs(w, "document.getElementById('sonic-imm-card-DIRECTOR').getAttribute('aria-checked')"))
        val bannerAfterSelect = evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: ""
        assertTrue("banner still says SMART stopped: $bannerAfterSelect", bannerAfterSelect.contains("SMART est arrêté"))
        assertTrue("banner names newly selected style", bannerAfterSelect.contains("Style sélectionné : CINEMATIC"))
        assertTrue("selected card shows optimistic SÉLECTIONNÉ", (evalJs(w, "document.getElementById('sonic-imm-card-CINEMATIC').innerText") ?: "").contains("SÉLECTIONNÉ"))
        assertTrue("no active badge before engine confirms", !(evalJs(w, "document.getElementById('sonic-imm-panel')") ?: "").contains("ACTIF"))

        // 4. Engine confirms active rendering: active/applied states and full diagnostics.
        val active = state(
            automation = "SMART", enabled = true, selected = "CINEMATIC", applied = "CINEMATIC",
            engineStyle = "CINEMATIC", busEnabled = true, busActive = true, appliedToAudio = true,
            phase = "maintien", renderedTextures = "Cordes de tension · Chœur lointain", renderedEvent = "Cordes de tension",
        )
        evalJs(w, "window.Sonic.applyState(" + JSONObject.quote(active) + ")")
        waitUntil("active CINEMATIC rendered") {
            (evalJs(w, "document.getElementById('sonic-imm-card-CINEMATIC').innerText") ?: "").contains("ACTIF · APPLIQUÉ")
        }
        val activeBanner = evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: ""
        assertTrue("active banner names applied style: $activeBanner", activeBanner.contains("style appliqué : CINEMATIC") && activeBanner.contains("ajout audible rendu"))
        val cineText = evalJs(w, "document.getElementById('sonic-imm-card-CINEMATIC').innerText") ?: ""
        assertTrue(cineText.contains("Appliqué — rendu réellement par le moteur") || cineText.contains("rendu réellement"))
        val diagText = evalJs(w, "document.getElementById('sonic-imm-diag').textContent") ?: ""
        for (needle in listOf(
            "Textures rendues : Cordes de tension · Chœur lointain",
            "Gains rendus : Cordes de tension 0.138 · Chœur lointain 0.108",
            "Événement détecté : Refrain | sélectionné : Cordes de tension | rendu : Cordes de tension",
            "Bus : RMS -27.5 dBFS | crête 0.080 FS",
            "Limiteur : activité 0.0 % des blocs actifs | GR 0.00 dB",
            "Ducking musique : -0.40 dB",
            "Mode local de secours (analyse DSP légère) | confiance : 66 % | repli local : oui",
        )) assertTrue("diagnostic must contain « $needle » in:\n$diagText", diagText.contains(needle))
        assertTrue("status line shows real render", (evalJs(w, "document.getElementById('sonic-imm-statusline').textContent") ?: "").contains("Rendu audio : oui"))
        // v0.21: the dedicated SMART tab really displays the musical intelligence, scene and sphere panels.
        assertTrue("analysis context shown", (evalJs(w, "document.getElementById('smart-an-char').textContent") ?: "").contains("Épique"))
        assertTrue("scene shown", (evalJs(w, "document.getElementById('smart-scene-line').textContent") ?: "").contains("Ouverture cinématographique"))
        assertTrue("rendered sphere shown", (evalJs(w, "document.getElementById('smart-sphere-badge').textContent") ?: "").contains("ONDE EN COURS"))
        assertTrue("advanced diagnostics filled", (evalJs(w, "document.getElementById('sonic-imm-diag2').textContent") ?: "").contains("Contexte estimé : Épique"))
        assertEquals("automation panel moved to SMART", "sonic-automation-panel", evalJs(w, "document.querySelector('main').children[1].id"))
        capture(w, ctx, "smart_immersive_webview_active.png")

        // 5. SMART running with ambience disabled: explicit banner, button and no false active badge.
        val disabled = state(automation = "SMART", enabled = false, selected = "DREAMSCAPE")
        evalJs(w, "window.Sonic.applyState(" + JSONObject.quote(disabled) + ")")
        waitUntil("disabled DREAMSCAPE rendered") {
            (evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: "").contains("n'est pas appliqué")
        }
        val disabledBanner = evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: ""
        assertTrue(disabledBanner.contains("désactivée") && disabledBanner.contains("Activez SMART Immersive"))
        assertEquals("ACTIVER SMART IMMERSIVE", evalJs(w, "document.getElementById('sonic-imm-toggle').textContent"))
        assertEquals("true", evalJs(w, "document.getElementById('sonic-imm-card-DREAMSCAPE').getAttribute('aria-checked')"))
        val allCardsText = evalJs(w, "document.getElementById('sonic-imm-cards').innerText") ?: ""
        assertFalse("no active badge when disabled: $allCardsText", allCardsText.contains("ACTIF · APPLIQUÉ"))
        assertTrue("DREAMSCAPE card marked inactive/not applied", allCardsText.contains("INACTIF · NON APPLIQUÉ"))
        capture(w, ctx, "smart_immersive_webview_disabled.png")
        val postedBeforeBtn = posts.size
        evalJs(w, "document.getElementById('sonic-imm-toggle').click()")
        waitUntil("explicit smartImmersive post") { posts.drop(postedBeforeBtn).any { it == "smartImmersive|" } }

        // 6. NO_OP: no addition is claimed.
        val noOp = state(automation = "SMART", enabled = true, selected = "DIRECTOR", applied = "DIRECTOR", noOp = true)
        evalJs(w, "window.Sonic.applyState(" + JSONObject.quote(noOp) + ")")
        waitUntil("NO_OP rendered") {
            (evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: "").contains("NO_OP")
        }
        assertTrue((evalJs(w, "document.getElementById('sonic-imm-banner').textContent") ?: "").contains("reste inchangé"))
        val noOpCards = evalJs(w, "document.getElementById('sonic-imm-cards').innerText") ?: ""
        assertFalse("no active badge on NO_OP", noOpCards.contains("ACTIF · APPLIQUÉ"))

        instr.runOnMainSync { w.destroy() }
    }
}
