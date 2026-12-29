package com.sonicsphere.core.stage

import com.sonicsphere.core.atmosphere.AtmosphereStyle

/**
 * SMART Cinematic Director v0.23 — sound library, spatial movements and stage models.
 *
 * The v0.22 atmosphere bus was made only of continuous band-limited noise: the user heard a
 * permanent hiss and no identifiable texture. v0.23 replaces that bus (for CINEMATIC and
 * DREAMSCAPE) by a library of REAL one-shot sounding gestures, each with its own synthesis
 * engine, duration, envelope and reverb send, staged by a music-event director and rendered
 * through the existing spatial primitives of the app (SpatialUnit HRTF-lite panner,
 * OrbitTrajectory, ReverbUnit).
 *
 * Every sound is original procedural synthesis (no recorded sample, no third-party material),
 * Apache-2.0, deterministic (seeded), bounded in time (never a permanent bed).
 */
enum class SoundFamily(val label: String) {
    NATURE("Nature"),
    AERIAL("Aérien"),
    CRYSTALLINE("Cristallin"),
    ORGANIC("Organique"),
    ELECTRONIC("Électronique et futuriste"),
    CINEMATIC("Cinématique"),
    ABSTRACT("Abstrait et spatial"),
}

/** Synthesis engine of one [StageSound]. Each engine has a genuinely different DSP structure. */
enum class SoundEngine {
    /** Inharmonic struck bell: 5 partials, mallet strike, partials decay faster with pitch. */
    BELL,
    /** Tuned bar / drum / low boom: inharmonic modal partials. */
    MODAL,
    /** Karplus-Strong plucked string (noise burst in a lossy delay line). */
    PLUCK,
    /** Warm additive pad: two detuned partial sets, slow attack, vibrato. */
    PAD,
    /** Bowed string: 8 harmonic partials, bow pressure movement, vibrato. */
    STRING,
    /** Piano-like struck string: inharmonic harmonics + hammer noise. */
    PIANO,
    /** Sine glissando (water drops, crystal drops, bird calls, sparkles) + 2nd harmonic. */
    CHIRP,
    /** Band-limited shaped noise with a filter sweep (whoosh, mist, wind, wave, riser). */
    NOISE,
    /** Pure sub sweep down (sub-drop). */
    SUB,
    /** Sequence of short chirps (rain droplets, birds, sparkles, particles). */
    SEQ_CHIRP,
    /** Sequence of plucks (harp arpeggio). */
    SEQ_PLUCK,
    /** Sequence of soft bells (ethereal notes). */
    SEQ_BELL,
    /** Sequence of damped sine pulses (pulsations, receding pulses). */
    SEQ_PULSE,
    // ---- v0.24 engines (improved synthesis + new sound families)
    /** Water drop physics: Minnaert bubble chirp that rises, cavity plop and a micro-bubble. */
    PLOP,
    /** Liquid surface: resonant band-passed swells with soft bubbles (ripples, waves). */
    LIQUID,
    /** Shaped granular noise (rain on leaves, wind in leaves): dense tiny band-passed grains. */
    STREAM,
    /** Breath / airy cloud: vowel-like band-passed noise with a slow formant sweep, soft attack. */
    BREATH,
    /** Struck glass: high inharmonic partials, soft mallet, long airy decay. */
    GLASS,
    /** Chime sequence: soft bell notes with close partials and gentle spacing. */
    CHIME,
    /** Musical glitch: short pitched blips with tiny gaps, never a noise burst. */
    GLITCH,
}

/**
 * Catalog entry of the v0.23 sound library. Parameter meaning depends on [engine]:
 *  - BELL / MODAL / PIANO: [freq] = fundamental (Hz), [ratio] = inharmonic stretch;
 *  - PLUCK: [freq] = string pitch, [ratio] = brightness (0..1);
 *  - PAD: [freq] = root, [ratio] = detune fraction;
 *  - STRING: [freq] = root, [ratio] = brightness / harmonic roll-off;
 *  - CHIRP: [freq] = start Hz, [ratio] = end/start ratio, [attackSec] = glide time;
 *  - NOISE: [freq] = start cutoff, [ratio] = end/start ratio (negative = rising envelope);
 *  - SUB: [freq] = start Hz, [ratio] = end/start ratio;
 *  - SEQ_*: [freq] = base pitch, [ratio] = pitch spread, [attackSec] = spacing between notes.
 */
enum class StageSound(
    val id: String,
    val label: String,
    val family: SoundFamily,
    val engine: SoundEngine,
    val durationSec: Float,
    val basePeak: Float,
    val reverbSend: Float,
    val freq: Float,
    val ratio: Float,
    val attackSec: Float,
    val decaySec: Float,
    val voiceSensitive: Boolean,
    val role: String,
) {
    // ---- Nature
    WATER_DROP("water_drop", "Goutte d'eau", SoundFamily.NATURE, SoundEngine.PLOP, 1.8f, 0.60f, 0.9f, 480f, 2.6f, 0.045f, 0.14f, false, "Goutte ronde : bulle qui monte, plop et micro-bulle"),
    RAIN_FINE("rain_fine", "Pluie fine", SoundFamily.NATURE, SoundEngine.STREAM, 3.6f, 0.36f, 0.5f, 2200f, 1.35f, 0.16f, 1.5f, false, "Patter granulaire irrégulier, jamais un grésillement continu"),
    WAVES_CALM("waves_calm", "Vague calme", SoundFamily.NATURE, SoundEngine.LIQUID, 4.2f, 0.32f, 0.7f, 420f, 1.7f, 1.1f, 1.6f, false, "Houle unique avec bulles et écume, sans boucle"),
    WIND_LIGHT("wind_light", "Vent léger", SoundFamily.NATURE, SoundEngine.BREATH, 3.4f, 0.28f, 0.5f, 520f, 1.9f, 0.9f, 1.2f, false, "Souffle de vent court, bandes de formants"),
    DISTANT_BIRDS("distant_birds", "Oiseaux lointains", SoundFamily.NATURE, SoundEngine.SEQ_CHIRP, 3.2f, 0.32f, 0.9f, 2300f, 1.4f, 0.9f, 0.09f, false, "Trois appels lointains"),
    DISTANT_THUNDER("distant_thunder", "Tonnerre distant", SoundFamily.NATURE, SoundEngine.NOISE, 4.6f, 0.42f, 0.9f, 90f, 1.25f, 0.25f, 2.2f, false, "Grondement grave lointain"),
    // ---- Aerial
    ATMOSPHERIC_VEIL("atmospheric_veil", "Voile atmosphérique", SoundFamily.AERIAL, SoundEngine.PAD, 5.5f, 0.36f, 1.0f, 174.6f, 0.004f, 1.2f, 2.0f, false, "Nappe aérienne qui se déploie"),
    ETHEREAL_BREATH("ethereal_breath", "Souffle éthéré", SoundFamily.AERIAL, SoundEngine.PAD, 5.0f, 0.34f, 1.0f, 261.6f, 0.006f, 0.8f, 1.8f, true, "Halo respirant au-dessus du morceau"),
    CELESTIAL_RESONANCE("celestial_resonance", "Résonance céleste", SoundFamily.AERIAL, SoundEngine.BELL, 5.0f, 0.36f, 1.2f, 523.25f, 0.92f, 0.35f, 2.6f, false, "Cloche lointaine à attaque douce"),
    MIST("mist", "Brume", SoundFamily.AERIAL, SoundEngine.BREATH, 4.4f, 0.30f, 0.8f, 1700f, 1.25f, 1.5f, 1.5f, false, "Voile de brume en formants, borné"),
    HALO("halo", "Halo", SoundFamily.AERIAL, SoundEngine.PAD, 5.2f, 0.34f, 1.0f, 220f, 0.005f, 1.0f, 1.8f, false, "Nappe chaude en quinte"),
    REVERSE_RISE("reverse_rise", "Montée inversée", SoundFamily.AERIAL, SoundEngine.NOISE, 2.8f, 0.40f, 1.1f, 280f, -7.0f, 0.02f, 0.05f, false, "Souffle qui gonfle puis se résout"),
    // ---- Crystalline
    SOFT_BELL("soft_bell", "Cloche douce", SoundFamily.CRYSTALLINE, SoundEngine.BELL, 3.6f, 0.42f, 1.0f, 659.25f, 1.0f, 0.008f, 2.0f, false, "Cloche douce, partiels inharmoniques"),
    CRYSTAL_DROP("crystal_drop", "Goutte cristalline", SoundFamily.CRYSTALLINE, SoundEngine.CHIRP, 2.2f, 0.44f, 1.0f, 2600f, 0.62f, 0.05f, 0.32f, false, "Goutte de verre descendante"),
    HARP_PLUCK("harp_pluck", "Harpe", SoundFamily.CRYSTALLINE, SoundEngine.PLUCK, 2.4f, 0.44f, 0.8f, 392f, 0.55f, 0.0f, 1.6f, false, "Corde pincée cristalline"),
    GLASS_RESONANCE("glass_resonance", "Résonance de verre", SoundFamily.CRYSTALLINE, SoundEngine.GLASS, 4.4f, 0.40f, 1.1f, 783.99f, 1.18f, 0.02f, 3.0f, false, "Verre frappé, partiels hauts inharmoniques, longue résonance"),
    ETHEREAL_NOTES("ethereal_notes", "Notes éthérées", SoundFamily.CRYSTALLINE, SoundEngine.SEQ_BELL, 4.2f, 0.36f, 1.1f, 523.25f, 1.25f, 0.42f, 1.4f, false, "Trois cloches espacées"),
    // ---- Organic
    BOWED_STRINGS("bowed_strings", "Cordes frottées", SoundFamily.ORGANIC, SoundEngine.STRING, 5.2f, 0.40f, 0.9f, 146.8f, 1.1f, 0.9f, 2.0f, false, "Archet lent, 8 harmoniques, vibrato"),
    PLUCKED_STRING("plucked_string", "Cordes pincées", SoundFamily.ORGANIC, SoundEngine.PLUCK, 2.6f, 0.42f, 0.7f, 196f, 0.45f, 0.0f, 1.8f, false, "Corde pincée grave"),
    LOW_PIANO("low_piano", "Piano grave", SoundFamily.ORGANIC, SoundEngine.PIANO, 4.8f, 0.42f, 0.9f, 110f, 0.4f, 0.006f, 2.4f, false, "Marteau doux sur corde grave"),
    SOFT_PERCUSSION("soft_percussion", "Percussion douce", SoundFamily.ORGANIC, SoundEngine.MODAL, 1.5f, 0.44f, 0.5f, 95f, 0.55f, 0.004f, 0.45f, false, "Peau douce, modes inharmoniques"),
    WOOD_RESONANCE("wood_resonance", "Résonance de bois", SoundFamily.ORGANIC, SoundEngine.MODAL, 1.8f, 0.42f, 0.6f, 261.6f, 2.2f, 0.003f, 0.55f, false, "Lame de bois, modes 1/3/5,4"),
    // ---- Electronic
    ATMOSPHERIC_SYNTH("atmospheric_synth", "Synthé atmosphérique", SoundFamily.ELECTRONIC, SoundEngine.PAD, 5.5f, 0.34f, 0.9f, 130.8f, 0.007f, 0.9f, 2.0f, false, "Nappe de synthèse désaccordée"),
    SOFT_PULSES("soft_pulses", "Pulsations", SoundFamily.ELECTRONIC, SoundEngine.SEQ_PULSE, 2.6f, 0.36f, 0.6f, 184f, 0.84f, 0.30f, 0.22f, false, "Pulsations décroissantes douces"),
    ARPEGGIO("arpeggio", "Arpège", SoundFamily.ELECTRONIC, SoundEngine.SEQ_PLUCK, 2.4f, 0.38f, 0.8f, 261.6f, 1.5f, 0.15f, 0.9f, false, "Cinq notes pincées montantes"),
    DIGITAL_SPARKLES("digital_sparkles", "Scintillements numériques", SoundFamily.ELECTRONIC, SoundEngine.SEQ_CHIRP, 3.2f, 0.26f, 1.0f, 3600f, 1.2f, 0.14f, 0.03f, false, "Brèves étincelles sinusoïdales"),
    METALLIC_RESONANCE("metallic_resonance", "Résonance métallique", SoundFamily.ELECTRONIC, SoundEngine.BELL, 3.6f, 0.36f, 0.9f, 196f, 1.55f, 0.01f, 1.6f, false, "Métal frappé, partiels serrés"),
    HARMONIC_DRONE("harmonic_drone", "Drone harmonique", SoundFamily.ELECTRONIC, SoundEngine.PAD, 6.0f, 0.34f, 0.9f, 98f, 0.003f, 1.4f, 2.4f, false, "Drone grave lent"),
    // ---- Cinematic
    CINEMATIC_IMPACT("cinematic_impact", "Impact cinématique", SoundFamily.CINEMATIC, SoundEngine.MODAL, 3.0f, 0.78f, 1.2f, 52f, 0.5f, 0.004f, 1.1f, false, "Boom grave et queue de frappe"),
    SUB_DROP("sub_drop", "Sub-drop", SoundFamily.CINEMATIC, SoundEngine.SUB, 2.4f, 0.70f, 0.5f, 86f, 0.36f, 0.02f, 1.1f, false, "Glissando sub 86 → 31 Hz"),
    WHOOSH("whoosh", "Whoosh", SoundFamily.CINEMATIC, SoundEngine.NOISE, 1.1f, 0.54f, 0.6f, 260f, 11f, 0.18f, 0.42f, false, "Traversée filtrée 260 → 2 800 Hz"),
    CINEMATIC_SWELL("cinematic_swell", "Swell cinématique", SoundFamily.CINEMATIC, SoundEngine.STRING, 4.6f, 0.40f, 1.0f, 87.3f, 0.9f, 1.7f, 1.6f, false, "Cordes qui gonflent avant le climax"),
    RISER("riser", "Riser", SoundFamily.CINEMATIC, SoundEngine.NOISE, 5.2f, 0.44f, 1.0f, 180f, -19f, 0.05f, 0.08f, false, "Montée filtrée 180 → 3 400 Hz"),
    REVERSE_IMPACT("reverse_impact", "Reverse impact", SoundFamily.CINEMATIC, SoundEngine.NOISE, 1.8f, 0.56f, 0.9f, 70f, -3f, 0.05f, 0.06f, false, "Grondement inversé coupé net"),
    STINGER("stinger", "Stinger", SoundFamily.CINEMATIC, SoundEngine.STRING, 1.8f, 0.48f, 0.8f, 220f, 0.8f, 0.03f, 0.7f, false, "Accent de cordes court"),
    // ---- Abstract / spatial
    PARTICLES("particles", "Particules", SoundFamily.ABSTRACT, SoundEngine.SEQ_CHIRP, 4.0f, 0.28f, 1.1f, 1500f, 1.9f, 0.19f, 0.05f, false, "Nuage de petites particules"),
    CIRCULAR_RESONANCE("circular_resonance", "Résonance circulaire", SoundFamily.ABSTRACT, SoundEngine.BELL, 4.6f, 0.34f, 1.2f, 392f, 1.08f, 0.25f, 2.6f, false, "Anneau résonant"),
    HARMONIC_WAVES("harmonic_waves", "Ondes harmoniques", SoundFamily.ABSTRACT, SoundEngine.PAD, 6.0f, 0.34f, 1.1f, 196f, 0.005f, 1.2f, 2.2f, false, "Ondes lentes superposées"),
    RECEDING_PULSES("receding_pulses", "Pulsations qui s'éloignent", SoundFamily.ABSTRACT, SoundEngine.SEQ_PULSE, 4.2f, 0.34f, 1.0f, 330f, 0.80f, 0.46f, 0.30f, false, "Sept impulsions décroissantes"),
    // ---- v0.24 new sounds (genuinely distinct synthesis, never duplicates of v0.23)
    // Water and nature
    WATER_PLOP_DEEP("water_plop_deep", "Goutte d'eau profonde", SoundFamily.NATURE, SoundEngine.PLOP, 2.0f, 0.58f, 0.9f, 300f, 2.1f, 0.012f, 0.24f, false, "Plop rond et profond : bulle qui remonte"),
    WATER_RIPPLE("water_ripple", "Ondes aquatiques", SoundFamily.NATURE, SoundEngine.LIQUID, 4.8f, 0.40f, 0.9f, 620f, 1.8f, 0.35f, 1.5f, false, "Ondelettes qui s'élargissent à la surface"),
    RAIN_ON_LEAVES("rain_on_leaves", "Pluie sur feuilles", SoundFamily.NATURE, SoundEngine.STREAM, 4.2f, 0.34f, 0.6f, 4200f, 1.5f, 0.5f, 1.6f, false, "Patter fin et irrégulier sur le feuillage"),
    WIND_IN_LEAVES("wind_in_leaves", "Vent dans les feuilles", SoundFamily.NATURE, SoundEngine.STREAM, 3.6f, 0.30f, 0.5f, 2400f, 0.7f, 0.9f, 1.3f, false, "Frôlement de feuilles porté par une brise"),
    GENTLE_WAVES("gentle_waves", "Vagues délicates", SoundFamily.NATURE, SoundEngine.LIQUID, 5.2f, 0.34f, 0.8f, 380f, 2.4f, 1.1f, 2.0f, false, "Houle douce avec écume"),
    // Atmospheres
    ETHEREAL_HALO("ethereal_halo", "Halo harmonique", SoundFamily.AERIAL, SoundEngine.PAD, 6.0f, 0.36f, 1.1f, 196f, 0.005f, 1.3f, 2.3f, true, "Halo chaud en quinte, sans attaque"),
    AIR_VEIL("air_veil", "Voile aérien", SoundFamily.AERIAL, SoundEngine.BREATH, 5.0f, 0.36f, 1.0f, 900f, 1.6f, 1.2f, 1.8f, false, "Souffle large et lent, jamais un bruit blanc"),
    SUSPENDED_RESONANCE("suspended_resonance", "Résonance suspendue", SoundFamily.AERIAL, SoundEngine.GLASS, 5.4f, 0.34f, 1.2f, 440f, 1.32f, 0.45f, 3.2f, false, "Verre tenu, vibrato lent, longue traîne"),
    CELESTIAL_TEXTURE("celestial_texture", "Texture céleste", SoundFamily.AERIAL, SoundEngine.PAD, 6.2f, 0.32f, 1.2f, 293.66f, 0.006f, 1.6f, 2.6f, false, "Nappe céleste en quinte et octave"),
    // Crystalline and melodic
    GLASS_HARP("glass_harp", "Harpe de verre", SoundFamily.CRYSTALLINE, SoundEngine.PLUCK, 2.8f, 0.44f, 0.9f, 523.25f, 0.62f, 0.0f, 1.9f, false, "Corde de verre pincée, brillante puis douce"),
    CRYSTAL_NOTES("crystal_notes", "Notes cristallines", SoundFamily.CRYSTALLINE, SoundEngine.CHIME, 4.4f, 0.34f, 1.1f, 783.99f, 1.0f, 0.55f, 1.6f, false, "Quatre notes de cristal espacées"),
    // Organic
    ETHEREAL_PIANO("ethereal_piano", "Piano éthéré", SoundFamily.ORGANIC, SoundEngine.PIANO, 4.6f, 0.40f, 1.0f, 261.63f, 0.42f, 0.01f, 2.8f, false, "Piano lointain, marteau feutré, longue résonance"),
    // Electronic and futuristic
    DEEP_PULSES("deep_pulses", "Pulsations profondes", SoundFamily.ELECTRONIC, SoundEngine.SEQ_PULSE, 4.0f, 0.42f, 0.7f, 64f, 0.86f, 0.52f, 0.36f, false, "Six impulsions basses feutrées"),
    ATMOSPHERIC_ARP("atmospheric_arp", "Arpège atmosphérique", SoundFamily.ELECTRONIC, SoundEngine.SEQ_PLUCK, 3.6f, 0.36f, 0.9f, 220f, 1.5f, 0.24f, 1.2f, false, "Arpège lent, cordes de synthèse feutrées"),
    SUBTLE_GLITCH("subtle_glitch", "Glitch musical discret", SoundFamily.ELECTRONIC, SoundEngine.GLITCH, 1.6f, 0.26f, 0.6f, 880f, 1.5f, 0.06f, 0.10f, false, "Micro-cellules mélodiques, jamais du bruit"),
    // Cinematic
    DEEP_RESONANCE("deep_resonance", "Résonance profonde", SoundFamily.CINEMATIC, SoundEngine.STRING, 5.4f, 0.40f, 0.9f, 55f, 1.0f, 1.2f, 2.4f, false, "Contrebasses et cors, nappe grave contenue"),
    CINEMATIC_END("cinematic_end", "Fin cinématique", SoundFamily.CINEMATIC, SoundEngine.PAD, 4.6f, 0.38f, 1.1f, 130.81f, 0.004f, 0.9f, 2.0f, false, "Accord ouvert qui s'éteint doucement"),
    // Abstract and spatial
    ORBITAL_RESONANCE("orbital_resonance", "Résonance orbitale", SoundFamily.ABSTRACT, SoundEngine.GLASS, 4.8f, 0.34f, 1.2f, 349.23f, 1.2f, 0.3f, 2.8f, false, "Verre lointain qui tourne"),
    SPHERICAL_PROPAGATION("spherical_propagation", "Propagation sphérique", SoundFamily.ABSTRACT, SoundEngine.LIQUID, 5.0f, 0.38f, 1.1f, 300f, 2.2f, 0.5f, 1.9f, false, "Trois anneaux d'onde successifs"),
    DIFFUSE_CLOUD("diffuse_cloud", "Nuage diffus", SoundFamily.ABSTRACT, SoundEngine.BREATH, 5.6f, 0.32f, 1.0f, 500f, 1.4f, 1.5f, 2.0f, false, "Masse d'air mouvante sans souffle permanent");

    companion object {
        fun byId(id: String): StageSound? = entries.firstOrNull { it.id == id }
    }
}

/** Musical events handled by the v0.23 stage director. */
enum class StageEvent(val label: String) {
    NONE("Aucun"),
    RISE("Montée"),
    DROP("Drop / climax"),
    BREAK("Break"),
    RESUME("Reprise"),
    CUT("Cut"),
    PHRASE_END("Fin de phrase"),
    ACCENT("Accent rythmique"),
    TRANSITION("Transition"),
    VOICE_IN("Entrée de voix"),
    VOICE_OUT("Sortie de voix"),
    WIDTH_CHANGE("Changement de largeur stéréo"),
    SILENCE("Silence / pause"),
}

/** One cue scheduled by the director and consumed by the audio engine (absolute wall clock). */
data class StageCueSpec(
    val atMs: Long,
    val sound: StageSound,
    val movement: StageMovement,
    /** Linear gain multiplier 0..1.2 applied on top of the sound base peak. */
    val gain: Float,
    /** Deterministic seed (per cue). */
    val seed: Int,
    /** True for cues that start a long evolving scene (used for diagnostics). */
    val sceneCue: Boolean = false,
    /** v0.24: spatial amount requested for this cue (0 = plain mono, 1 = full movement). */
    val spatialGain: Float = 1f,
)

/**
 * Honest snapshot of the v0.23 stage direction, computed on the control thread. The audio
 * thread telemetry (what was really rendered) is merged by EngineHub into the diagnostics.
 */
data class StagePlan(
    val timestampMs: Long,
    val style: AtmosphereStyle,
    val enabled: Boolean,
    /** Last musical event detected by the v0.23 detector at this tick (or a carried recent one). */
    val event: StageEvent = StageEvent.NONE,
    val eventConfidence: Float = 0f,
    val eventLatencyMs: Int = -1,
    val eventReason: String = "",
    /** Current scene label ("" when none, "Repos artistique" during an explicit rest). */
    val scene: String = "",
    val sceneStartedAtMs: Long = 0L,
    val sceneEndsAtMs: Long = 0L,
    val rest: Boolean = false,
    val restRemainingMs: Long = 0L,
    val noOp: Boolean = true,
    /** Chosen sound / movement of the current decision (for diagnostics). */
    val sound: StageSound? = null,
    val movement: StageMovement? = null,
    /** Cues scheduled at or after [timestampMs] (consumed by the EngineHub scheduler). */
    val cues: List<StageCueSpec> = emptyList(),
    val reason: String = "",
    val character: String = "",
    /** Cue budget counters. */
    val cuesInWindow: Int = 0,
    val voicesBudget: Int = 0,
    // ---- v0.24: musical profile, artistic selection and real spatial gain (all optional, defaults keep v0.23 callers valid).
    val profile: String = "",
    val profileConfidence: Float = 0f,
    val profileReason: String = "",
    val context: String = "",
    val voicePresent: Boolean = false,
    val bassHeavy: Boolean = false,
    val soundCompatibility: Float = 0f,
    val soundReason: String = "",
    val refusalReason: String = "",
    val refusals: Int = 0,
    val spatialGainRequested: Float = 0f,
    val spatialGainApplied: Float = 0f,
    val spatialEngine: String = "",
)

/**
 * v0.23 — spatial movements. Every entry has a REAL DSP trajectory: [pose] writes
 * out[0] = azimuth (rad, -PI/2..PI/2), out[1] = elevation cue (-1..1),
 * out[2] = distance (0..1), out[3] = spread (0..1, extra stereo width/reverb openness),
 * out[4] = gain multiplier (0..1.2). Progress p goes from 0 to 1 over the cue lifetime.
 *
 * All trajectories are deterministic, allocation-free and balanced over a full run unless the
 * movement itself is directional (a cut crossing L → R is deliberately asymmetric over its
 * short life, and the director alternates directions).
 */
enum class StageMovement(val label: String, val family: MovementFamily) {
    // Horizontal
    LEFT_TO_RIGHT("Gauche → droite", MovementFamily.HORIZONTAL),
    RIGHT_TO_LEFT("Droite → gauche", MovementFamily.HORIZONTAL),
    CENTER_TO_LEFT("Centre → gauche", MovementFamily.HORIZONTAL),
    CENTER_TO_RIGHT("Centre → droite", MovementFamily.HORIZONTAL),
    ROUND_TRIP("Aller-retour", MovementFamily.HORIZONTAL),
    PENDULUM("Pendule", MovementFamily.HORIZONTAL),
    HORIZONTAL_ORBIT("Orbite horizontale", MovementFamily.HORIZONTAL),
    // Spherical / aquatic
    CENTER_BURST("Center Burst", MovementFamily.SPHERICAL),
    SPHERICAL_WAVE("Spherical Wave", MovementFamily.SPHERICAL),
    EXPANDING_RING("Expanding Ring", MovementFamily.SPHERICAL),
    DOUBLE_WAVE("Double Wave", MovementFamily.SPHERICAL),
    RIPPLE("Ripple", MovementFamily.SPHERICAL),
    RIPPLE_CASCADE("Ripple Cascade", MovementFamily.SPHERICAL),
    WATER_DROP("Water Drop", MovementFamily.SPHERICAL),
    RADIAL_DIFFUSION("Radial Diffusion", MovementFamily.SPHERICAL),
    SPHERICAL_FADE("Spherical Fade", MovementFamily.SPHERICAL),
    INFINITE_WAVE("Infinite Wave", MovementFamily.SPHERICAL),
    WAVE_COLLISION("Wave Collision", MovementFamily.SPHERICAL),
    WAVE_REFLECTION("Wave Reflection", MovementFamily.SPHERICAL),
    // Depth
    NEAR_TO_FAR("Near to Far", MovementFamily.DEPTH),
    FAR_TO_NEAR("Far to Near", MovementFamily.DEPTH),
    FLYBY("Flyby", MovementFamily.DEPTH),
    DEPTH_ORBIT("Depth Orbit", MovementFamily.DEPTH),
    RECEDING_ECHO("Receding Echo", MovementFamily.DEPTH),
    APPROACHING_PULSE("Approaching Pulse", MovementFamily.DEPTH),
    FOREGROUND_TO_BACKGROUND("Foreground to Background", MovementFamily.DEPTH),
    // Simulated vertical
    ASCENDING("Ascending", MovementFamily.VERTICAL),
    DESCENDING("Descending", MovementFamily.VERTICAL),
    FLOATING("Floating", MovementFamily.VERTICAL),
    FALLING_PARTICLES("Falling Particles", MovementFamily.VERTICAL),
    RISING_PARTICLES("Rising Particles", MovementFamily.VERTICAL),
    // Complex
    SPIRAL_IN("Spiral In", MovementFamily.COMPLEX),
    SPIRAL_OUT("Spiral Out", MovementFamily.COMPLEX),
    HELIX("Helix", MovementFamily.COMPLEX),
    DOUBLE_ORBIT("Double Orbit", MovementFamily.COMPLEX),
    CROSS_ORBIT("Cross Orbit", MovementFamily.COMPLEX),
    SPHERICAL_ORBIT("Spherical Orbit", MovementFamily.COMPLEX),
    WAVE_SPIRAL("Wave Spiral", MovementFamily.COMPLEX),
    EXPANDING_GALAXY("Expanding Galaxy", MovementFamily.COMPLEX),
    SURROUNDING_PULSE("Surrounding Pulse", MovementFamily.COMPLEX),
    PASSING_SPHERE("Passing Sphere", MovementFamily.COMPLEX),
    // ---- v0.24 new movements (real full-excursion trajectories, see MovementTrajectories)
    /** Stone in calm water: centre → expanding sphere → orbit around the listener → receding → dissolve. */
    STONE_IN_WATER("Pierre dans l'eau", MovementFamily.SPHERICAL),
    /** Circular propagation: successive rings travelling around the head (front→side→rear→other side). */
    CIRCULAR_PROPAGATION("Propagation circulaire", MovementFamily.SPHERICAL),
    /** Full surround sweep: two turns around the listener with a rear passage. */
    SURROUND_SWEEP("Balayage englobant", MovementFamily.COMPLEX),
    /** Convergence spiral: from the outer sphere into the centre. */
    CONVERGENCE_SPIRAL("Spirale de convergence", MovementFamily.COMPLEX),
    /** Front sphere to back sphere (simulated rear cue, honest limits). */
    SPHERE_FRONT_TO_BACK("Devant → derrière", MovementFamily.DEPTH),
    /** Back sphere to front sphere. */
    SPHERE_BACK_TO_FRONT("Derrière → devant", MovementFamily.DEPTH);

    /**
     * Writes the pose of the movement at progress [p] (0..1) into [out] (size >= 5).
     * [phase] is a per-cue deterministic offset in 0..1 (decorrelates repeated movements).
     */
    fun pose(p: Float, phase: Float, out: FloatArray) {
        MovementTrajectories.pose(this, p.coerceIn(0f, 1f), phase, out)
    }
}

enum class MovementFamily(val label: String) {
    HORIZONTAL("Horizontaux"),
    SPHERICAL("Sphériques et aquatiques"),
    DEPTH("Profondeur"),
    VERTICAL("Verticaux simulés"),
    COMPLEX("Complexes"),
}

/** Orchestration of the three layers: analysis (events) -> direction (scenes) -> cues. */
class StageAnalysis(
    val valid: Boolean,
    val silence: Boolean,
    val clipping: Boolean,
    val energy: Float,
    val flux: Float,
    val brightness: Float,
    val density: Float,
    val voice: Boolean,
    val width: Float,
    val section: String,
    val character: String,
    val characterConfidence: Float,
)
