package com.sonicsphere.core.atmosphere

/**
 * SMART Immersive 2.0 — v0.21 sound library, artistic contexts and provenance.
 *
 * Chain (separate, independently testable layers):
 *  1. Musical analysis: LocalMusicAnalyzer (lightweight DSP) + optional CLAP2-M / emotion42 model.
 *  2. Sound-direction / scene direction: SoundDirectionEngine (which texture, when, for how long,
 *     where, when to stay silent = NO_OP / artistic rest, spatial blooms, contextual events).
 *  3. DSP rendering: AtmosphereMixer (independent stereo bus, preallocated, no I/O) +
 *     Spherical propagation layer (center -> expansion -> receding diffusion -> silence).
 *
 * Every texture, event and spatial bloom is original procedural synthesis written for Sonic
 * Sphere: no recorded material and no third-party sample is shipped. All are Apache-2.0.
 *
 * v0.21 library audit result: the 12 textures were rewritten to remove the periodical "wave"
 * amplitude modulation and the bright hiss of the v0.19/v0.20 generators. New textures use
 * slow irregular random-walk movement instead of sinusoidal LFOs; "Cristaux cristallins" becomes
 * sparse crystalline particles instead of continuous high-frequency noise. Identifiers are kept
 * so existing profiles, tests and diagnostics stay compatible.
 */

/** Style presets for the sound-direction bus. [maxBedLevel] is a hard peak ceiling (linear FS). */
enum class AtmosphereStyle(
    val label: String,
    val displayName: String,
    val maxBedLevel: Float,
    val maxTextures: Int,
    val allowsEvents: Boolean,
    val shortDescription: String,
    val riseTauSec: Float = 2.5f,
    val releaseTauSec: Float = 3.0f,
    val eventCooldownMs: Long = 8_000L,
) {
    /** Subtle, elegant direction: one light texture, no sound effect, respects the song. */
    DIRECTOR(
        "Director", "DIRECTOR", 0.10f, 1, false,
        "Enrichissement subtil et naturel. Préservation maximale du morceau.",
        riseTauSec = 2.6f, releaseTauSec = 3.2f, eventCooldownMs = 10_000L,
    ),
    /** Film-score direction: built scenes (depth, breadth, tension, transitions), never permanent. */
    CINEMATIC(
        "Cinematic", "CINEMATIC", 0.22f, 2, true,
        "Profondeur, ampleur, tension musicale et accents cinématographiques.",
        riseTauSec = 1.8f, releaseTauSec = 2.6f, eventCooldownMs = 8_000L,
    ),
    /** Dreamlike direction: evolving scenes, intimate/airy/expansive, slow spatial propagation. */
    DREAMSCAPE(
        "Dreamscape", "DREAMSCAPE", 0.27f, 3, true,
        "Atmosphère aérienne, onirique et spatialisée.",
        riseTauSec = 2.2f, releaseTauSec = 3.0f, eventCooldownMs = 10_000L,
    ),
}

/** Categories of the offline sound library (all categories are represented in the library). */
enum class TextureCategory(val label: String) {
    DEEP_PAD("Nappes profondes"),
    AIR_TEXTURE("Textures aériennes"),
    NATURE("Ambiances naturelles"),
    ORGANIC("Ambiances organiques"),
    CRYSTALLINE("Textures cristallines"),
    MYSTERIOUS("Atmosphères mystérieuses"),
    CINEMATIC("Sons cinématographiques"),
    SPATIAL("Spatial"),
    TRANSITION("Transitions"),
    ABSTRACT("Textures abstraites"),
    ACCENT("Accents"),
    SOFT_IMPACT("Impacts doux"),
}

/** v0.21 families requested by the sound-library review (a direction, not a quota). */
enum class TextureFamily(val label: String) {
    NATURE("Nature"),
    AERIAL("Aérien"),
    CRYSTALLINE("Cristallin"),
    ORGANIC("Organique"),
    CINEMATIC("Cinématographique"),
    SPATIAL("Spatial"),
    ABSTRACT("Abstrait"),
    TRANSITION("Transition"),
}

/**
 * Musical contexts estimated locally by [LocalMusicAnalyzer]. They are explicit heuristics, never
 * a claim of perfect emotion recognition: uncertainty always favours NO_OP or a discreet scene.
 */
enum class MusicalContext(val label: String) {
    CALM("Calme"),
    MELANCHOLIC("Mélancolique"),
    EPIC("Épique"),
    INTENSE("Intense"),
    BUILD("Montée en puissance"),
    BREAK("Rupture / respiration"),
    TRANSITION("Transition"),
    NEUTRAL("Neutre"),
}

/**
 * Fused musical understanding handed to the old v0.15 director (kept for backward compatibility
 * and for its dedicated tests). The v0.19+ pipeline uses [ImmersiveAnalysis] instead.
 * Emotion values are normalised 0..1; NaN means "unknown" and must never be guessed.
 */
data class AtmosphereCue(
    val valence: Float = Float.NaN,
    val arousal: Float = Float.NaN,
    val energy: Float = 0f,
    val confidence: Float = 0f,
    val atmosphere: String = "UNKNOWN",
    val transition: Boolean = false,
    val section: String = "UNKNOWN",
    val silence: Boolean = false,
    val clipping: Boolean = false,
    val voiceAnchor: Boolean = false,
    val timestampMs: Long = 0L,
)

/** Kind of procedural texture. Every texture is synthesised locally, no sample is shipped. */
enum class TextureKind {
    SUB_DRONE, AIR_SHEEN, NIGHT_HAZE, DISTANT_CHOIR,
    CINEMA_STRINGS, DEEP_BRASS, TENSION_RISER,
    CRYSTAL_CHIMES, ORGANIC_BREATH, ETHEREAL_CHOIR, NOCTURNAL_PAD, SUB_PULSE,
}

/**
 * Library entry with provenance, licence and the v0.21 contextual metadata:
 * preferred / avoided musical contexts, maximum scene duration, cooldown, spatial behaviour and
 * incompatibilities. All textures are generated by our own DSP code (no recorded material, no
 * third-party sample), released with Sonic Sphere under Apache-2.0.
 */
data class AtmosphereTexture(
    val id: String,
    val name: String,
    val kind: TextureKind,
    val category: TextureCategory,
    /** Low/high spectral region occupied by the texture, used for masking decisions. */
    val bandLowHz: Float,
    val bandHighHz: Float,
    /** Normalised base peak (linear) before style level. */
    val basePeak: Float,
    /** Target inter-channel correlation (1 = mono, 0 = wide); textures never go anti-phase. */
    val stereoCoherence: Float,
    /** True when the texture occupies the voice band and must duck on vocals. */
    val masksVoice: Boolean,
    val provenance: String,
    val license: String = "Apache-2.0 (Sonic Sphere)",
    val tags: List<String> = emptyList(),
    val filterDescription: String = "Bande limitée par synthèse",
    val spatialDescription: String = "Centré, stéréo corrélée",
    val integratedLevel: String = "0,10 / 0,22 / 0,27 FS (plafond Director / Cinematic / Dreamscape)",
    // ---- v0.21 contextuelle metadata (defaults keep old library entries valid).
    val family: TextureFamily = TextureFamily.ABSTRACT,
    /** Contexts where this texture brings something to the music. */
    val preferredContexts: Set<MusicalContext> = MusicalContext.entries.toSet(),
    /** Contexts where it is discouraged (e.g. epic texture in a breathing passage). */
    val avoidedContexts: Set<MusicalContext> = emptySet(),
    /** Longest continuous use allowed inside one scene (seconds). */
    val maxSceneSeconds: Float = 24f,
    /** Minimum time before the same texture can be selected again (seconds). */
    val cooldownSeconds: Float = 40f,
    /** Perceived role of the texture in a scene (diagnostic text). */
    val role: String = "Nappe d'ambiance discrète",
    /** True when the texture is used for sparse, airy or crystalline identity moments. */
    val spatialBehavior: String = spatialDescription,
    /** Other texture ids with which it must not be stacked. */
    val incompatibleWith: Set<String> = emptySet(),
) {
    /** Generated in real time: there is no audio file to hash. */
    val sourceType: String get() = "Synthèse procédurale originale (aucun fichier échantillon)"
    val format: String get() = "PCM temps réel, 48 kHz, stéréo"
    val durationSeconds: Float get() = 0f
    val attribution: String get() = "Sonic Sphere (aucune attribution tierce requise)"
    val restrictions: String get() = "Aucune restriction commerciale (Apache-2.0)"
}

/** One-shot atmospheric events ("bruitages"). 0..2 are the legacy v0.18 chime/swell/sparkle. */
enum class AtmosphereEventKind(
    val label: String,
    val category: TextureCategory,
    val durationSec: Float,
    val peak: Float,
) {
    CHIME("Carillon doux", TextureCategory.ACCENT, 2.6f, 0.16f),
    AIR_SWELL("Nappe d'air", TextureCategory.TRANSITION, 2.8f, 0.15f),
    SPARKLE("Étincelle", TextureCategory.ACCENT, 2.4f, 0.13f),
    SOFT_IMPACT("Impact doux", TextureCategory.SOFT_IMPACT, 3.0f, 0.14f),
    CINEMATIC_SWELL("Montée cinématographique", TextureCategory.TRANSITION, 3.6f, 0.11f),
    CINEMATIC_RISER("Souffle montant", TextureCategory.TRANSITION, 3.2f, 0.10f),
    CRYSTAL_SHOWER("Pluie de cristaux", TextureCategory.CRYSTALLINE, 3.6f, 0.085f),
    DREAM_SWEEP("Balayage onirique", TextureCategory.MYSTERIOUS, 3.8f, 0.085f),
    ORGANIC_BLOOM("Éclosion organique", TextureCategory.ORGANIC, 3.6f, 0.085f),
    CINEMATIC_MARK("Souffle de fin de phrase", TextureCategory.ACCENT, 1.8f, 0.075f),
}

data class AtmosphereEvent(
    val kind: AtmosphereEventKind,
    val id: String,
    val name: String,
    val category: TextureCategory,
    val durationSeconds: Float,
    val peakLevel: Float,
    val provenance: String = "Synthèse procédurale originale non tonale (bruit filtré, enveloppes douces sans clic), graine fixe, aucun échantillon",
    val license: String = "Apache-2.0 (Sonic Sphere)",
    val tags: List<String> = emptyList(),
    // ---- v0.21 contextuelle metadata.
    val preferredContexts: Set<MusicalContext> = setOf(MusicalContext.NEUTRAL),
    val avoidedContexts: Set<MusicalContext> = emptySet(),
    val cooldownSeconds: Float = 20f,
    val spatialBehavior: String = "Centré (identique gauche/droite), aucun biais d'oreille",
)

/**
 * v0.21 — spherical propagation one-shots ("propagation sphérique"). Separate from the 10
 * atmospheric events so the existing event contract stays intact: a bloom is born at the centre,
 * expands through symmetric early reflections with progressive widening, recedes with a falling
 * low-pass cutoff (air absorption / distance) and ends in silence. Stereo illusion only: a plain
 * stereo output cannot provide true 3D binaural rendering, and this engine never claims it does.
 */
enum class SpatialBloomKind(val label: String, val durationSec: Float, val peak: Float, val brightness: Float) {
    CALM_BLOOM("Onde calme", 7.0f, 0.095f, 0.35f),
    DEEP_BLOOM("Propagation profonde", 9.5f, 0.105f, 0.55f),
    EPIC_BLOOM("Ouverture sphérique", 10.0f, 0.115f, 0.90f),
    SHIFT_BLOOM("Dérive spatiale", 8.0f, 0.085f, 0.65f),
}

data class SpatialBloom(
    val kind: SpatialBloomKind,
    val id: String,
    val name: String,
    val category: TextureCategory,
    val durationSeconds: Float,
    val peakLevel: Float,
    val family: TextureFamily,
    val preferredContexts: Set<MusicalContext>,
    val avoidedContexts: Set<MusicalContext>,
    val cooldownSeconds: Float,
    val provenance: String,
    val license: String = "Apache-2.0 (Sonic Sphere)",
    val spatialBehavior: String = "Naissance centrée, élargissement symétrique, éloignement et extinction",
)

/** Bounded, original offline library: 12 textures + 10 one-shot events + 4 spatial blooms. */
object AtmosphereLibrary {
    const val SIZE = 12

    private const val PROV_SEED = "Synthèse procédurale originale non tonale (bruit filtré façonné, mouvement aléatoire lent non périodique, graine fixe, aucun échantillon, aucun oscillateur)"

    val textures: List<AtmosphereTexture> = listOf(
        AtmosphereTexture(
            id = "sub_drone", name = "Nappe profonde", kind = TextureKind.SUB_DRONE,
            category = TextureCategory.DEEP_PAD,
            bandLowHz = 30f, bandHighHz = 110f, basePeak = 0.52f, stereoCoherence = 0.96f, masksVoice = false,
            provenance = "$PROV_SEED (bruit brun double passe-bas < 110 Hz, dérive aléatoire lente 0,9 s)",
            tags = listOf("profond", "sub", "chaud"),
            filterDescription = "Bruit brun passe-bas 2 pôles ≤ 110 Hz, dérive non périodique",
            spatialDescription = "Large et centré (cohérence 0,96), profondeur stable",
            family = TextureFamily.AERIAL,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK, MusicalContext.NEUTRAL),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD, MusicalContext.TRANSITION),
            maxSceneSeconds = 24f, cooldownSeconds = 42f,
            role = "Socle de profondeur discret",
            incompatibleWith = setOf("sub_pulse"),
        ),
        AtmosphereTexture(
            id = "air_sheen", name = "Souffle d'air", kind = TextureKind.AIR_SHEEN,
            category = TextureCategory.AIR_TEXTURE,
            bandLowHz = 180f, bandHighHz = 1100f, basePeak = 0.34f, stereoCoherence = 0.72f, masksVoice = false,
            provenance = "$PROV_SEED (bruit rose adouci 180–1 100 Hz, très léger souffle aigu à −18 dB, dérive aléatoire 1,4 s)",
            tags = listOf("aérien", "souffle", "doux", "léger"),
            filterDescription = "Bande 180–1 100 Hz, pente douce, dérive non périodique",
            spatialDescription = "Stéréo large et douce (cohérence 0,72), aucun biais",
            family = TextureFamily.AERIAL,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK, MusicalContext.INTENSE, MusicalContext.NEUTRAL),
            avoidedContexts = setOf(MusicalContext.BUILD, MusicalContext.TRANSITION),
            maxSceneSeconds = 22f, cooldownSeconds = 36f,
            role = "Respiration aérienne très discrète",
            incompatibleWith = setOf("night_haze"),
        ),
        AtmosphereTexture(
            id = "night_haze", name = "Brise lointaine", kind = TextureKind.NIGHT_HAZE,
            category = TextureCategory.NATURE,
            bandLowHz = 160f, bandHighHz = 700f, basePeak = 0.32f, stereoCoherence = 0.74f, masksVoice = true,
            provenance = "$PROV_SEED (bruit passe-bande doux 160–700 Hz, rafales irrégulières non périodiques, aucun bruit de vagues)",
            tags = listOf("nature", "brise", "lointain", "doux"),
            filterDescription = "Bande 160–700 Hz, rafales aléatoires lentes non périodiques",
            spatialDescription = "Éloignée, large et enveloppante (cohérence 0,74)",
            family = TextureFamily.NATURE,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.EPIC, MusicalContext.BUILD, MusicalContext.TRANSITION),
            maxSceneSeconds = 18f, cooldownSeconds = 52f,
            role = "Ambiance naturelle lointaine, jamais permanente",
            incompatibleWith = setOf("air_sheen"),
        ),
        AtmosphereTexture(
            id = "distant_choir", name = "Chœur lointain", kind = TextureKind.DISTANT_CHOIR,
            category = TextureCategory.CINEMATIC,
            bandLowHz = 170f, bandHighHz = 1000f, basePeak = 0.40f, stereoCoherence = 0.90f, masksVoice = true,
            provenance = "$PROV_SEED (chœur de souffle non tempéré : bruit façonné par 3 formants 280/540/820 Hz, dérive lente)",
            tags = listOf("chœur", "cinématique", "voix", "lointain"),
            filterDescription = "3 formants de bruit 280/540/820 Hz, souffle lent non périodique",
            spatialDescription = "Chœur large et centré (cohérence 0,90)",
            family = TextureFamily.CINEMATIC,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.EPIC, MusicalContext.BREAK),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD),
            maxSceneSeconds = 22f, cooldownSeconds = 44f,
            role = "Présence chorale lointaine pour l'émotion",
        ),
        AtmosphereTexture(
            id = "cinema_strings", name = "Cordes de tension", kind = TextureKind.CINEMA_STRINGS,
            category = TextureCategory.CINEMATIC,
            bandLowHz = 90f, bandHighHz = 1300f, basePeak = 0.42f, stereoCoherence = 0.86f, masksVoice = true,
            provenance = "$PROV_SEED (archet de bruit non tonal 90–1 300 Hz, pression irrégulière non périodique)",
            tags = listOf("cordes", "tension", "cinématique", "drame"),
            filterDescription = "Bande 90–1 300 Hz, résonances larges, pression d'archet aléatoire",
            spatialDescription = "Grande scène stéréo, centrage préservé (cohérence 0,86)",
            family = TextureFamily.CINEMATIC,
            preferredContexts = setOf(MusicalContext.EPIC, MusicalContext.INTENSE, MusicalContext.BUILD, MusicalContext.TRANSITION),
            avoidedContexts = setOf(MusicalContext.CALM, MusicalContext.BREAK),
            maxSceneSeconds = 20f, cooldownSeconds = 38f,
            role = "Tension narrative et ampleur",
        ),
        AtmosphereTexture(
            id = "deep_brass", name = "Cuivres profonds", kind = TextureKind.DEEP_BRASS,
            category = TextureCategory.CINEMATIC,
            bandLowHz = 42f, bandHighHz = 340f, basePeak = 0.46f, stereoCoherence = 0.94f, masksVoice = false,
            provenance = "$PROV_SEED (souffle grave non tonal 42–340 Hz, enveloppe douce non périodique)",
            tags = listOf("cuivres", "ample", "puissant", "cinématique"),
            filterDescription = "Bande 42–340 Hz, résonance large, dérive lente",
            spatialDescription = "Large et profond, centré (cohérence 0,94)",
            family = TextureFamily.CINEMATIC,
            preferredContexts = setOf(MusicalContext.EPIC, MusicalContext.INTENSE, MusicalContext.BUILD),
            avoidedContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK),
            maxSceneSeconds = 18f, cooldownSeconds = 46f,
            role = "Ampleur grave pour les moments épiques",
            incompatibleWith = setOf("sub_drone"),
        ),
        AtmosphereTexture(
            id = "tension_riser", name = "Nappe montante", kind = TextureKind.TENSION_RISER,
            category = TextureCategory.TRANSITION,
            bandLowHz = 110f, bandHighHz = 1600f, basePeak = 0.36f, stereoCoherence = 0.82f, masksVoice = true,
            provenance = "$PROV_SEED (souffle filtré dont la bande monte lentement de 150 à 900 Hz sur un cycle long de 32 s ; aucun oscillateur)",
            tags = listOf("montée", "tension", "transition", "suspense"),
            filterDescription = "Bande passante balayée 150→900 Hz sur cycle lent 32 s",
            spatialDescription = "Stéréo corrélée 0,82, sans biais",
            family = TextureFamily.TRANSITION,
            preferredContexts = setOf(MusicalContext.BUILD, MusicalContext.TRANSITION),
            avoidedContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK, MusicalContext.EPIC),
            maxSceneSeconds = 16f, cooldownSeconds = 48f,
            role = "Montée réservée aux builds et transitions",
            incompatibleWith = setOf("crystal_chimes"),
        ),
        AtmosphereTexture(
            id = "crystal_chimes", name = "Particules cristallines", kind = TextureKind.CRYSTAL_CHIMES,
            category = TextureCategory.CRYSTALLINE,
            bandLowHz = 2300f, bandHighHz = 6500f, basePeak = 0.24f, stereoCoherence = 0.68f, masksVoice = false,
            provenance = "$PROV_SEED (grains de bruit aigu 2,3–6,5 kHz, enveloppes de Hann douces, tirage aléatoire irrégulier, aucun oscillateur, aucun grésillement continu)",
            tags = listOf("cristallin", "onirique", "particules", "brillant"),
            filterDescription = "Grains doux passe-bande 2,3–6,5 kHz, densité irrégulière",
            spatialDescription = "Grains répartis symétriquement gauche/droite, énergie L/R égale",
            family = TextureFamily.CRYSTALLINE,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.EPIC, MusicalContext.BREAK, MusicalContext.NEUTRAL),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD, MusicalContext.TRANSITION),
            maxSceneSeconds = 18f, cooldownSeconds = 40f,
            role = "Scintillement cristallin sparse, jamais continu",
            incompatibleWith = setOf("tension_riser"),
        ),
        AtmosphereTexture(
            id = "organic_breath", name = "Souffle organique", kind = TextureKind.ORGANIC_BREATH,
            category = TextureCategory.ORGANIC,
            bandLowHz = 200f, bandHighHz = 900f, basePeak = 0.36f, stereoCoherence = 0.76f, masksVoice = true,
            provenance = "$PROV_SEED (bruit passe-bande organique 200–900 Hz, respiration irrégulière non périodique, aucun souffle sifflant)",
            tags = listOf("organique", "souffle", "vivant", "chaleureux"),
            filterDescription = "Bande 200–900 Hz, enveloppe organique irrégulière",
            spatialDescription = "Stéréo naturelle corrélée 0,76",
            family = TextureFamily.ORGANIC,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK, MusicalContext.EPIC),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.TRANSITION),
            maxSceneSeconds = 22f, cooldownSeconds = 38f,
            role = "Chaleur intime et présence humaine",
        ),
        AtmosphereTexture(
            id = "ethereal_choir", name = "Chœur éthéré", kind = TextureKind.ETHEREAL_CHOIR,
            category = TextureCategory.SPATIAL,
            bandLowHz = 260f, bandHighHz = 1500f, basePeak = 0.32f, stereoCoherence = 0.68f, masksVoice = true,
            provenance = "$PROV_SEED (chœur d'air non tempéré 260–1 500 Hz, formants doux 380/720/1 150 Hz, dérive lente non périodique)",
            tags = listOf("éthéré", "chœur", "flottant", "onirique", "spatial"),
            filterDescription = "Bruit à formants doux 380/720/1 150 Hz, dérive lente",
            spatialDescription = "Stéréo large et douce (cohérence 0,68), mouvement orbital symétrique en Dreamscape",
            family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.EPIC, MusicalContext.TRANSITION, MusicalContext.BREAK),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD),
            maxSceneSeconds = 24f, cooldownSeconds = 36f,
            role = "Espace choral flottant, cœur de Dreamscape",
        ),
        AtmosphereTexture(
            id = "nocturnal_pad", name = "Nappe nocturne", kind = TextureKind.NOCTURNAL_PAD,
            category = TextureCategory.DEEP_PAD,
            bandLowHz = 48f, bandHighHz = 380f, basePeak = 0.40f, stereoCoherence = 0.90f, masksVoice = false,
            provenance = "$PROV_SEED (nappe de bruit chaud 48–380 Hz, dérive aléatoire 1,8 s ; aucun oscillateur ni accord fixe)",
            tags = listOf("nuit", "nappe", "contemplatif", "profond", "spatial"),
            filterDescription = "Bruit chaud passe-bas 380 Hz, dérive non périodique",
            spatialDescription = "Large, centrée, enveloppante (cohérence 0,90)",
            family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.EPIC, MusicalContext.BREAK),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD),
            maxSceneSeconds = 24f, cooldownSeconds = 42f,
            role = "Nappe nocturne enveloppante",
            incompatibleWith = setOf("sub_drone"),
        ),
        AtmosphereTexture(
            id = "sub_pulse", name = "Pulsation abstraite", kind = TextureKind.SUB_PULSE,
            category = TextureCategory.ABSTRACT,
            bandLowHz = 30f, bandHighHz = 80f, basePeak = 0.44f, stereoCoherence = 0.97f, masksVoice = false,
            provenance = "$PROV_SEED (bruit sub 30–80 Hz, pulsation irrégulière douce non périodique ; aucun oscillateur)",
            tags = listOf("sub", "pulsation", "abstrait", "discret"),
            filterDescription = "Bruit sub 30–80 Hz, enveloppe irrégulière douce",
            spatialDescription = "Mono-centre (cohérence 0,97)",
            family = TextureFamily.ABSTRACT,
            preferredContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD, MusicalContext.TRANSITION, MusicalContext.NEUTRAL),
            avoidedContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK),
            maxSceneSeconds = 16f, cooldownSeconds = 50f,
            role = "Soutien abstrait des passages intenses",
            incompatibleWith = setOf("sub_drone"),
        ),
    )

    val events: List<AtmosphereEvent> = AtmosphereEventKind.entries.map { k ->
        AtmosphereEvent(
            kind = k, id = "evt_" + k.name.lowercase(), name = k.label, category = k.category,
            durationSeconds = k.durationSec, peakLevel = k.peak,
            tags = listOf(k.category.label.lowercase(), "one-shot", "sans clic"),
            preferredContexts = when (k) {
                AtmosphereEventKind.SOFT_IMPACT, AtmosphereEventKind.CINEMATIC_RISER -> setOf(MusicalContext.EPIC, MusicalContext.BUILD, MusicalContext.INTENSE)
                AtmosphereEventKind.CINEMATIC_MARK -> setOf(MusicalContext.TRANSITION, MusicalContext.BREAK, MusicalContext.CALM)
                AtmosphereEventKind.CRYSTAL_SHOWER -> setOf(MusicalContext.CALM, MusicalContext.EPIC, MusicalContext.TRANSITION)
                AtmosphereEventKind.DREAM_SWEEP -> setOf(MusicalContext.BUILD, MusicalContext.TRANSITION, MusicalContext.EPIC)
                AtmosphereEventKind.ORGANIC_BLOOM -> setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK)
                AtmosphereEventKind.CINEMATIC_SWELL -> setOf(MusicalContext.EPIC, MusicalContext.TRANSITION, MusicalContext.CALM, MusicalContext.NEUTRAL)
                else -> setOf(MusicalContext.NEUTRAL)
            },
            avoidedContexts = when (k) {
                AtmosphereEventKind.SOFT_IMPACT, AtmosphereEventKind.CINEMATIC_RISER, AtmosphereEventKind.CINEMATIC_SWELL ->
                    setOf(MusicalContext.MELANCHOLIC, MusicalContext.BREAK)
                AtmosphereEventKind.CRYSTAL_SHOWER, AtmosphereEventKind.DREAM_SWEEP ->
                    setOf(MusicalContext.MELANCHOLIC)
                else -> emptySet()
            },
            cooldownSeconds = when (k) {
                AtmosphereEventKind.CINEMATIC_MARK -> 16f
                AtmosphereEventKind.CRYSTAL_SHOWER, AtmosphereEventKind.ORGANIC_BLOOM -> 22f
                else -> 20f
            },
        )
    }

    /** v0.21 spherical propagation library (separate layer, 4 blooms). */
    val blooms: List<SpatialBloom> = listOf(
        SpatialBloom(
            kind = SpatialBloomKind.CALM_BLOOM, id = "bloom_calm", name = SpatialBloomKind.CALM_BLOOM.label,
            category = TextureCategory.SPATIAL, durationSeconds = SpatialBloomKind.CALM_BLOOM.durationSec,
            peakLevel = SpatialBloomKind.CALM_BLOOM.peak, family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK),
            avoidedContexts = setOf(MusicalContext.INTENSE, MusicalContext.BUILD),
            cooldownSeconds = 26f,
            provenance = "$PROV_SEED (onde de bruit filtré centrée, élargissement symétrique, coupure descendante, extinction douce ; illusion psychoacoustique stéréo, pas de rendu binaural 3D réel)",
        ),
        SpatialBloom(
            kind = SpatialBloomKind.DEEP_BLOOM, id = "bloom_deep", name = SpatialBloomKind.DEEP_BLOOM.label,
            category = TextureCategory.SPATIAL, durationSeconds = SpatialBloomKind.DEEP_BLOOM.durationSec,
            peakLevel = SpatialBloomKind.DEEP_BLOOM.peak, family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.MELANCHOLIC, MusicalContext.INTENSE, MusicalContext.BUILD, MusicalContext.TRANSITION),
            avoidedContexts = setOf(MusicalContext.CALM),
            cooldownSeconds = 28f,
            provenance = "$PROV_SEED (propagation profonde et sombre, naissance centrée, réflexions précoces symétriques, éloignement passe-bas ; illusion stéréo)",
        ),
        SpatialBloom(
            kind = SpatialBloomKind.EPIC_BLOOM, id = "bloom_epic", name = SpatialBloomKind.EPIC_BLOOM.label,
            category = TextureCategory.SPATIAL, durationSeconds = SpatialBloomKind.EPIC_BLOOM.durationSec,
            peakLevel = SpatialBloomKind.EPIC_BLOOM.peak, family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.EPIC, MusicalContext.INTENSE),
            avoidedContexts = setOf(MusicalContext.CALM, MusicalContext.MELANCHOLIC, MusicalContext.BREAK),
            cooldownSeconds = 30f,
            provenance = "$PROV_SEED (ouverture sphérique ample, centre → expansion → éloignement, cutoff descendant, extinction douce ; illusion stéréo)",
        ),
        SpatialBloom(
            kind = SpatialBloomKind.SHIFT_BLOOM, id = "bloom_shift", name = SpatialBloomKind.SHIFT_BLOOM.label,
            category = TextureCategory.SPATIAL, durationSeconds = SpatialBloomKind.SHIFT_BLOOM.durationSec,
            peakLevel = SpatialBloomKind.SHIFT_BLOOM.peak, family = TextureFamily.SPATIAL,
            preferredContexts = setOf(MusicalContext.TRANSITION, MusicalContext.BREAK, MusicalContext.CALM),
            avoidedContexts = setOf(MusicalContext.INTENSE),
            cooldownSeconds = 24f,
            provenance = "$PROV_SEED (dérive spatiale : largeur et réflexions évolutives, énergie gauche/droite symétrique ; illusion stéréo)",
        ),
    )

    fun indexOf(id: String): Int = textures.indexOfFirst { it.id == id }

    fun texture(id: String): AtmosphereTexture? = textures.firstOrNull { it.id == id }

    fun bloom(kind: SpatialBloomKind): SpatialBloom = blooms.first { it.kind == kind }

    /** Style-specific default one-shot sequence (used when no explicit event kind is requested). */
    fun styleEventKinds(style: AtmosphereStyle?): List<AtmosphereEventKind> = when (style) {
        AtmosphereStyle.CINEMATIC -> listOf(
            AtmosphereEventKind.SOFT_IMPACT, AtmosphereEventKind.CINEMATIC_SWELL, AtmosphereEventKind.CINEMATIC_RISER,
        )
        AtmosphereStyle.DREAMSCAPE -> listOf(
            AtmosphereEventKind.CRYSTAL_SHOWER, AtmosphereEventKind.DREAM_SWEEP, AtmosphereEventKind.ORGANIC_BLOOM,
        )
        else -> listOf(AtmosphereEventKind.CHIME, AtmosphereEventKind.AIR_SWELL, AtmosphereEventKind.SPARKLE)
    }

    /** True when the texture belongs to the style's identity palette. */
    fun isPreferredForStyle(index: Int, style: AtmosphereStyle): Boolean = when (style) {
        AtmosphereStyle.DIRECTOR -> textures[index].id in DIRECTOR_IDS
        AtmosphereStyle.CINEMATIC -> textures[index].id in CINEMATIC_IDS
        AtmosphereStyle.DREAMSCAPE -> textures[index].id in DREAMSCAPE_IDS
    }

    val DIRECTOR_IDS = setOf("air_sheen", "sub_drone", "sub_pulse", "nocturnal_pad")
    val CINEMATIC_IDS = setOf("sub_drone", "cinema_strings", "deep_brass", "tension_riser", "distant_choir", "nocturnal_pad", "air_sheen")
    val DREAMSCAPE_IDS = setOf("crystal_chimes", "ethereal_choir", "organic_breath", "air_sheen", "night_haze", "nocturnal_pad", "distant_choir")
}
