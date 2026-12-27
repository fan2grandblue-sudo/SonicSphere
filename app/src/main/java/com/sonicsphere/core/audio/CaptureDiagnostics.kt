package com.sonicsphere.core.audio

/** The nine real stages of the external-capture pipeline, in chronological order. */
enum class CaptureStep(val number: Int, val title: String) {
    CONSENT(1, "Autorisation MediaProjection"),
    SERVICE(2, "Service de capture (mediaProjection)"),
    RECORD_INIT(3, "Initialisation AudioRecord"),
    RECORD_ACTIVE(4, "Capture active (AudioRecord)"),
    PCM_RECEIVED(5, "Échantillons PCM reçus"),
    SIGNAL_PRESENT(6, "Signal non silencieux"),
    PCM_TO_DSP(7, "PCM transmis au moteur DSP"),
    DSP_PROCESSED(8, "Signal traité par le DSP"),
    AUDIO_OUTPUT(9, "Sortie audio fonctionnelle"),
}

enum class StepState { OK, WAITING, WARNING, FAILED }

data class StepResult(val step: CaptureStep, val state: StepState, val detail: String)

/** Overall verdict of the external-capture diagnostic. Never collapsed into a cosmetic "active". */
enum class CaptureVerdict(val label: String) {
    INACTIVE("Capture inactive"),
    NEEDS_PERMISSION("Permission micro (RECORD_AUDIO) requise"),
    STARTING("Démarrage de la capture…"),
    INTERRUPTED("Capture interrompue"),
    WAITING_FOR_PCM("Capture autorisée — aucun échantillon PCM reçu"),
    PCM_STOPPED("Flux PCM arrêté ou interrompu"),
    SILENT_PCM("Flux PCM silencieux — aucun signal audible"),
    PCM_NOT_PROCESSED("PCM reçu mais non traité par le moteur"),
    DSP_ACTIVE("Signal PCM traité par le moteur DSP"),
    NO_OUTPUT("Traitement actif mais sortie audio muette ou arrêtée"),
    ERROR("Erreur de capture"),
    UNSUPPORTED("Capture non prise en charge"),
}

/** Anonymous description of an active Android playback configuration (no app identity). */
data class ActivePlaybackInfo(
    val usage: String,
    val state: String,
    val captureAllowed: Boolean,
    val started: Boolean,
)

/** Aggregate of the anonymous playback configurations reported by the platform. */
data class PlaybackActivity(
    val total: Int = 0,
    val started: Int = 0,
    val mediaOrGame: Int = 0,
    val captureAllowed: Int = 0,
    val captureBlockedByPolicy: Int = 0,
) {
    /** Short French summary. Source apps are never named: public APIs only expose anonymous data. */
    fun summary(): String = when {
        total == 0 -> "Aucun lecteur actif détecté par Android"
        started == 0 -> "$total lecteur(s) connu(s), aucun en cours de lecture"
        else -> buildString {
            append("$started lecteur(s) en lecture ($mediaOrGame avec usage média/jeu)")
            append(" · politique de capture : $captureAllowed autorisée, $captureBlockedByPolicy bloquée")
        }
    }
}

object PlaybackActivityAnalyzer {
    /** Pure aggregation: only started/paused players are counted as playback activity. */
    fun analyze(list: List<ActivePlaybackInfo>): PlaybackActivity {
        val visible = list.filter { it.state == "lecture" || it.state == "pause" }
        return PlaybackActivity(
            total = visible.size,
            started = visible.count { it.started },
            mediaOrGame = visible.count { it.usage == "média" || it.usage == "jeu" },
            captureAllowed = visible.count { it.captureAllowed },
            captureBlockedByPolicy = visible.count { !it.captureAllowed },
        )
    }
}

/** Everything the nine-step diagnostic needs. Pure data, no Android type. */
data class CaptureDiagInput(
    val nowMs: Long,
    val requested: Boolean = false,
    val recordAudioGranted: Boolean = false,
    val consentGranted: Boolean = false,
    val serviceForeground: Boolean = false,
    val serviceError: String = "",
    val recordInitialized: Boolean = false,
    val recordInitError: String = "",
    val recordActive: Boolean = false,
    val recordError: String = "",
    val sessionStartedAtMs: Long = 0L,
    val capturedFrames: Long = 0L,
    val lastFrameAtMs: Long = 0L,
    val rmsDb: Float = -120f,
    val peak: Float = 0f,
    val nonSilentFrames: Long = 0L,
    val framesConsumed: Long = 0L,
    val lastConsumedAtMs: Long = 0L,
    val lastDspRenderAtMs: Long = 0L,
    val dspOutputPeak: Float = 0f,
    val lastOutputWriteAtMs: Long = 0L,
    val outputTrackReady: Boolean = false,
    val error: Boolean = false,
    val unsupported: Boolean = false,
    val interrupted: Boolean = false,
    val noAudioTimeoutMs: Long = 1500L,
    val stallTimeoutMs: Long = 1500L,
    val dspTimeoutMs: Long = 1500L,
    val outputTimeoutMs: Long = 2000L,
    val activePlayback: PlaybackActivity = PlaybackActivity(),
)

data class CaptureDiagnostics(
    val verdict: CaptureVerdict,
    val steps: List<StepResult>,
    val advice: String,
)

/**
 * Pure nine-step diagnostic of the external capture chain:
 * consent → foreground service → AudioRecord init → recording → PCM received → non-silent signal →
 * PCM consumed by the DSP → DSP rendered → audio output written.
 *
 * Each step is reported separately, with honest WAITING/WARNING/FAILED states. A session that
 * simply exists is never reported as processing audio.
 */
object CaptureDiagnosticsEngine {
    const val SILENCE_DB = -75f
    const val OUTPUT_AUDIBLE_PEAK = 0.0002f

    fun assess(i: CaptureDiagInput): CaptureDiagnostics {
        val now = i.nowMs
        val freshFrame = i.lastFrameAtMs > 0L && now - i.lastFrameAtMs <= i.noAudioTimeoutMs
        val freshSilent = i.lastFrameAtMs > 0L && now - i.lastFrameAtMs <= i.noAudioTimeoutMs && i.rmsDb <= SILENCE_DB
        val freshSignal = freshFrame && i.rmsDb > SILENCE_DB && i.nonSilentFrames > 0L
        val freshConsumed = i.framesConsumed > 0L && i.lastConsumedAtMs > 0L && now - i.lastConsumedAtMs <= i.stallTimeoutMs
        val freshDsp = i.lastDspRenderAtMs > 0L && now - i.lastDspRenderAtMs <= i.dspTimeoutMs
        val freshOut = i.lastOutputWriteAtMs > 0L && now - i.lastOutputWriteAtMs <= i.outputTimeoutMs
        val sinceStart = if (i.sessionStartedAtMs > 0L) (now - i.sessionStartedAtMs).coerceAtLeast(0L) else 0L

        val steps = ArrayList<StepResult>(CaptureStep.entries.size)

        // 1. Consent (MediaProjection + RECORD_AUDIO).
        val consentState: StepState
        val consentDetail: String
        when {
            !i.requested -> { consentState = StepState.WAITING; consentDetail = "Aucune session de capture demandée." }
            !i.recordAudioGranted -> { consentState = StepState.FAILED; consentDetail = "Permission micro (RECORD_AUDIO) non accordée." }
            i.consentGranted -> { consentState = StepState.OK; consentDetail = "Consentement MediaProjection obtenu pour cette session (écran entier)." }
            i.unsupported -> { consentState = StepState.FAILED; consentDetail = "Capture audio de lecture non prise en charge." }
            i.error || i.interrupted -> { consentState = StepState.FAILED; consentDetail = i.serviceError.ifBlank { "Consentement refusé ou non obtenu." } }
            else -> { consentState = StepState.WAITING; consentDetail = "En attente du consentement utilisateur." }
        }
        steps += StepResult(CaptureStep.CONSENT, consentState, consentDetail)

        // 2. Foreground service with mediaProjection type.
        val serviceState: StepState
        val serviceDetail: String
        when {
            i.serviceForeground -> { serviceState = StepState.OK; serviceDetail = "Service de premier plan actif (types mediaPlayback + mediaProjection)." }
            i.serviceError.isNotBlank() -> { serviceState = StepState.FAILED; serviceDetail = i.serviceError }
            i.interrupted -> { serviceState = StepState.FAILED; serviceDetail = "Service de capture arrêté (projection interrompue ou session fermée)." }
            i.error && !i.consentGranted -> { serviceState = StepState.WAITING; serviceDetail = "Service non démarré (consentement absent)." }
            i.consentGranted -> { serviceState = StepState.WAITING; serviceDetail = "Démarrage du service de capture…" }
            else -> { serviceState = StepState.WAITING; serviceDetail = "En attente du consentement." }
        }
        steps += StepResult(CaptureStep.SERVICE, serviceState, serviceDetail)

        // 3. AudioRecord initialised.
        val initState: StepState
        val initDetail: String
        when {
            i.recordInitialized -> { initState = StepState.OK; initDetail = "AudioRecord initialisé (PCM 16 bits stéréo, 48 kHz demandé, source de capture de lecture)." }
            i.recordInitError.isNotBlank() -> { initState = StepState.FAILED; initDetail = i.recordInitError }
            i.unsupported -> { initState = StepState.FAILED; initDetail = "AudioRecord / AudioPlaybackCapture indisponible sur cet appareil." }
            i.serviceForeground -> { initState = StepState.WAITING; initDetail = "Initialisation d'AudioRecord…" }
            else -> { initState = StepState.WAITING; initDetail = "En attente du service de capture." }
        }
        steps += StepResult(CaptureStep.RECORD_INIT, initState, initDetail)

        // 4. AudioRecord recording.
        val activeState: StepState
        val activeDetail: String
        when {
            i.recordActive -> { activeState = StepState.OK; activeDetail = "AudioRecord en cours d'enregistrement (RECORDSTATE_RECORDING)." }
            i.recordError.isNotBlank() -> { activeState = StepState.FAILED; activeDetail = i.recordError }
            i.interrupted -> { activeState = StepState.FAILED; activeDetail = i.recordError.ifBlank { "Session de capture interrompue." } }
            i.error -> { activeState = StepState.FAILED; activeDetail = "Session de capture arrêtée ou refusée." }
            i.recordInitialized -> { activeState = StepState.WAITING; activeDetail = "Démarrage de l'enregistrement…" }
            else -> { activeState = StepState.WAITING; activeDetail = "En attente de l'initialisation d'AudioRecord." }
        }
        steps += StepResult(CaptureStep.RECORD_ACTIVE, activeState, activeDetail)

        // 5. PCM received.
        val audioActive = i.recordActive && !i.error && !i.unsupported && !i.interrupted
        val pcmState: StepState
        val pcmDetail: String
        when {
            !audioActive && i.capturedFrames <= 0L -> { pcmState = StepState.WAITING; pcmDetail = "Aucune session active." }
            i.capturedFrames > 0L && freshFrame -> {
                pcmState = StepState.OK
                pcmDetail = "${i.capturedFrames} trames PCM reçues (dernière il y a ${(now - i.lastFrameAtMs).coerceAtLeast(0L)} ms)."
            }
            i.capturedFrames > 0L -> {
                pcmState = StepState.FAILED
                pcmDetail = "Plus aucun PCM depuis ${(now - i.lastFrameAtMs).coerceAtLeast(0L)} ms : source arrêtée, changée, ou capture refusée."
            }
            sinceStart >= i.noAudioTimeoutMs -> {
                pcmState = StepState.FAILED
                pcmDetail = "Aucun PCM reçu depuis le démarrage (${sinceStart} ms). " + sourceHint(i.activePlayback)
            }
            else -> { pcmState = StepState.WAITING; pcmDetail = "En attente des premiers échantillons PCM…" }
        }
        steps += StepResult(CaptureStep.PCM_RECEIVED, pcmState, pcmDetail)

        // 6. Non-silent signal.
        val signalState: StepState
        val signalDetail: String
        when {
            freshSignal -> {
                signalState = StepState.OK
                signalDetail = "Signal audible détecté : RMS ${"%.1f".format(i.rmsDb)} dBFS, crête ${"%.3f".format(i.peak)}."
            }
            freshSilent -> {
                signalState = StepState.WARNING
                signalDetail = "PCM reçu mais silencieux (RMS ≤ ${SILENCE_DB.toInt()} dBFS) : " + silentHint(i.activePlayback)
            }
            !freshFrame -> { signalState = StepState.WAITING; signalDetail = "Pas de PCM frais à analyser." }
            else -> { signalState = StepState.WAITING; signalDetail = "En attente d'un signal non silencieux." }
        }
        steps += StepResult(CaptureStep.SIGNAL_PRESENT, signalState, signalDetail)

        // 7. PCM consumed by the DSP engine.
        val toDspState: StepState
        val toDspDetail: String
        when {
            freshConsumed -> { toDspState = StepState.OK; toDspDetail = "${i.framesConsumed} trames consommées par le moteur DSP (dernière il y a ${(now - i.lastConsumedAtMs).coerceAtLeast(0L)} ms)." }
            freshFrame -> { toDspState = StepState.FAILED; toDspDetail = "Du PCM est reçu mais le moteur DSP ne le consomme pas : lecture Sonic Sphere arrêtée, en pause, ou une autre source est sélectionnée." }
            else -> { toDspState = StepState.WAITING; toDspDetail = "En attente de PCM à consommer." }
        }
        steps += StepResult(CaptureStep.PCM_TO_DSP, toDspState, toDspDetail)

        // 8. DSP rendered.
        val dspState: StepState
        val dspDetail: String
        when {
            freshDsp && freshConsumed && freshSignal -> {
                dspState = StepState.OK
                dspDetail = "Le moteur rend des blocs en continu depuis le flux capturé (sortie crête ${"%.3f".format(i.dspOutputPeak)})."
            }
            freshDsp && freshConsumed && freshSilent -> { dspState = StepState.WARNING; dspDetail = "Le moteur traite le flux, mais celui-ci est silencieux : aucun effet audible possible." }
            freshConsumed && !freshDsp -> { dspState = StepState.FAILED; dspDetail = "PCM consommé mais aucun rendu DSP récent : le thread audio est arrêté ou bloqué." }
            else -> { dspState = StepState.WAITING; dspDetail = "En attente d'un flux PCM traité." }
        }
        steps += StepResult(CaptureStep.DSP_PROCESSED, dspState, dspDetail)

        // 9. Audio output written.
        val outState: StepState
        val outDetail: String
        when {
            freshDsp && freshOut && i.outputTrackReady && freshSignal && i.dspOutputPeak > OUTPUT_AUDIBLE_PEAK -> {
                outState = StepState.OK
                outDetail = "AudioTrack actif et alimenté : sortie non silencieuse (crête ${"%.3f".format(i.dspOutputPeak)})."
            }
            freshDsp && freshOut && i.outputTrackReady && freshSignal -> {
                outState = StepState.FAILED
                outDetail = "AudioTrack écrit, mais la sortie est silencieuse alors qu'un signal audible est traité (crête ${"%.4f".format(i.dspOutputPeak)})."
            }
            freshDsp && (!freshOut || !i.outputTrackReady) -> { outState = StepState.FAILED; outDetail = "Le DSP rend des blocs mais la sortie audio n'est plus alimentée (AudioTrack arrêté ou erreur)." }
            freshDsp && freshOut -> { outState = StepState.WAITING; outDetail = "Sortie alimentée, en attente d'un signal audible à restituer." }
            else -> { outState = StepState.WAITING; outDetail = "En attente du flux traité." }
        }
        steps += StepResult(CaptureStep.AUDIO_OUTPUT, outState, outDetail)

        val verdict = verdict(i, freshFrame, freshSilent, freshSignal, freshConsumed, freshDsp, freshOut, sinceStart)
        val advice = advice(verdict, i)
        return CaptureDiagnostics(verdict, steps, advice)
    }

    private fun sourceHint(p: PlaybackActivity): String = when {
        p.started == 0 -> "Aucun lecteur actif n'est détecté par Android : lancez la musique dans l'application source."
        p.captureBlockedByPolicy > 0 -> "Un lecteur actif a une politique de capture bloquée (ALLOW_CAPTURE_BY_NONE) : il ne peut pas être capturé."
        else -> "Un lecteur actif est détecté : l'application refuse peut-être la capture (politique ou usage non capturable), ou le consentement ne couvre pas tout l'écran."
    }

    private fun silentHint(p: PlaybackActivity): String = when {
        p.started == 0 -> "aucun lecteur actif détecté (musique en pause ou source muette)."
        p.captureBlockedByPolicy > 0 -> "un lecteur actif a une politique de capture bloquée (DRM, opting-out) : seuls des échantillons silencieux sont fournis."
        else -> "lecteur actif détecté mais son flux n'est pas routé vers la capture (usage autre que média/jeu/inconnu, protection DRM, ou application non capturable)."
    }

    private fun verdict(
        i: CaptureDiagInput, freshFrame: Boolean, freshSilent: Boolean, freshSignal: Boolean,
        freshConsumed: Boolean, freshDsp: Boolean, freshOut: Boolean, sinceStart: Long,
    ): CaptureVerdict {
        if (i.unsupported) return CaptureVerdict.UNSUPPORTED
        if (i.interrupted) return CaptureVerdict.INTERRUPTED
        if (i.error) return CaptureVerdict.ERROR
        if (!i.requested) return CaptureVerdict.INACTIVE
        if (!i.recordAudioGranted) return CaptureVerdict.NEEDS_PERMISSION
        if (!i.recordActive) {
            return when (i.recordInitError) {
                "" -> CaptureVerdict.STARTING
                else -> CaptureVerdict.ERROR
            }
        }
        if (i.capturedFrames <= 0L) {
            return if (sinceStart >= i.noAudioTimeoutMs) CaptureVerdict.WAITING_FOR_PCM else CaptureVerdict.STARTING
        }
        if (!freshFrame) return CaptureVerdict.PCM_STOPPED
        if (freshSilent && !freshSignal) return CaptureVerdict.SILENT_PCM
        if (!freshConsumed) return CaptureVerdict.PCM_NOT_PROCESSED
        if (!freshDsp) return CaptureVerdict.PCM_NOT_PROCESSED
        if (!freshOut || !i.outputTrackReady || i.dspOutputPeak <= OUTPUT_AUDIBLE_PEAK) return CaptureVerdict.NO_OUTPUT
        return CaptureVerdict.DSP_ACTIVE
    }

    private fun advice(v: CaptureVerdict, i: CaptureDiagInput): String = when (v) {
        CaptureVerdict.INACTIVE -> "Aucune capture en cours. Utilisez « Démarrer la capture » : Android demandera l'autorisation de partager l'écran entier, puis lancez la musique dans l'application source."
        CaptureVerdict.NEEDS_PERMISSION -> "Accordez la permission micro (RECORD_AUDIO), nécessaire à toute capture audio de lecture."
        CaptureVerdict.STARTING -> "Session en cours de démarrage. Si cet état dure plus de 2 secondes, consultez le journal technique ci-dessous."
        CaptureVerdict.WAITING_FOR_PCM -> if (i.activePlayback.started == 0) {
            "La capture est ouverte mais aucun lecteur actif n'est détecté. Lancez la lecture dans YouTube, Musicolet ou un autre lecteur, puis vérifiez le journal."
        } else {
            "Un lecteur joue mais aucun PCM n'arrive. L'application source refuse la capture (politique de capture ou usage non capturable), ou le partage d'écran ne couvre pas tout l'écran. Aucun contournement n'est tenté."
        }
        CaptureVerdict.INTERRUPTED -> "La capture a été interrompue (partage d'écran arrêté, verrouillage de l'écran ou erreur AudioRecord). Relancez la capture : Android redemandera le consentement."
        CaptureVerdict.PCM_STOPPED -> "Le flux s'est arrêté (application source en pause/fermée, ou partage interrompu). Relancez la lecture ou redémarrez la capture."
        CaptureVerdict.SILENT_PCM -> "Le flux arrive mais il est silencieux. Vérifiez que le volume de l'application source n'est pas à zéro et que son audio n'est pas protégé (DRM) ou exclu de la capture. Aucun contournement n'est tenté."
        CaptureVerdict.PCM_NOT_PROCESSED -> "Le PCM arrive mais Sonic Sphere ne le traite pas : appuyez sur Lecture dans Sonic Sphere, vérifiez que la source « Capture externe » est active et que SMART/MIX n'ont pas changé de source."
        CaptureVerdict.DSP_ACTIVE -> "Le signal capturé est réellement traité. Le son original continue d'être joué par l'application source : la copie traitée s'ajoute (écho possible)."
        CaptureVerdict.NO_OUTPUT -> "Le moteur traite le flux mais la sortie audio n'est pas alimentée : vérifiez le volume de Sonic Sphere, la sortie choisie et le journal."
        CaptureVerdict.ERROR -> "Erreur de capture : consultez le message et le journal technique. Corrigez la cause avant de relancer."
        CaptureVerdict.UNSUPPORTED -> "Cet appareil ne prend pas en charge la capture audio de lecture (AudioPlaybackCapture)."
    }
}


/**
 * In-memory technical journal of the capture chain (never contains audio samples, only
 * timestamps, counts, states and error messages). Bounded ring buffer; shown in the
 * diagnostic panel and never persisted.
 */
object CaptureJournal {
    private const val MAX_LINES = 160
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(tag: String, message: String) {
        val now = System.currentTimeMillis()
        val sec = (now / 1000L) % 86400L
        val stamp = "%02d:%02d:%02d.%03d".format(sec / 3600, (sec % 3600) / 60, sec % 60, now % 1000L)
        lines.addLast("$stamp [$tag] $message")
        while (lines.size > MAX_LINES) lines.removeFirst()
    }

    @Synchronized
    fun snapshot(): List<String> = lines.toList()

    @Synchronized
    fun clear() = lines.clear()
}
