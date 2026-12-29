package com.sonicsphere.core.stage

/** Musical environment estimated locally by [MusicProfileAnalyzerV024] (never a title/artist ID). */
enum class MusicProfile(val label: String) {
    ELECTRONIC_DENSE("Électronique dense"),
    ELECTRONIC_VOCAL("Électronique avec voix"),
    ELECTRONIC_AMBIENT("Électronique atmosphérique"),
    ORCHESTRAL("Orchestral / cinématique"),
    ROCK("Rock / groupe"),
    ACOUSTIC_CALM("Calme acoustique / piano"),
    MELANCHOLIC("Mélancolique"),
    AMBIENT("Ambiant / spatial"),
    UNKNOWN("Indéterminé");

    val electronic: Boolean get() = this == ELECTRONIC_DENSE || this == ELECTRONIC_VOCAL || this == ELECTRONIC_AMBIENT
    val acoustic: Boolean get() = this == ACOUSTIC_CALM || this == MELANCHOLIC
}

/** Artistic tags used by the v0.24 compatibility rules. */
enum class SoundTag {
    AQUATIC, NATURE, AIR, BELL, CRYSTALLINE, MELODIC, PIANO, HARP, STRINGS, PAD, PULSE, ARP, GLITCH,
    IMPACT, RISER, WHOOSH, SUB, BASS, PERCUSSIVE, TEXTURE, ETHEREAL, ORGANIC, ELECTRONIC, CINEMATIC, ABSTRACT,
    VOICE_SENSITIVE, BRIGHT, HEAVY_BODY,
}

/**
 * Artistic metadata of one sound (v0.24):
 *  - [affinity]: profiles the sound fits naturally;
 *  - [acceptable]: profiles where it can be used with a lower score;
 *  - [refused]: incompatible profiles (hard refusal for the dense/climactic events);
 *  - [phraseEndAllowed]: profiles where the sound may close a phrase (bells/crystalline sounds are
 *    NEVER generic phrase-end effects: outside these profiles they are refused with a reason).
 */
data class SoundMeta(
    val sound: StageSound,
    val affinity: Set<MusicProfile>,
    val acceptable: Set<MusicProfile>,
    val refused: Set<MusicProfile>,
    val tags: Set<SoundTag>,
    val rarity: Float,
    val phraseEndAllowed: Set<MusicProfile>,
)

/** Snapshot of the musical context used by the sound selector and the diagnostics. */
data class MusicalContextV024(
    val profile: MusicProfile = MusicProfile.UNKNOWN,
    val confidence: Float = 0f,
    val reason: String = "",
    val voice: Boolean = false,
    val bassHeavy: Boolean = false,
    val dense: Boolean = false,
    val bright: Boolean = false,
    val calm: Boolean = false,
    val melodicRisk: Boolean = false,
    val energy: Float = 0f,
)

/** Intent of a cue role inside a scene (drives the score and the hard rules). */
enum class SoundIntent {
    SCENE_OPEN, SCENE_BODY, SCENE_VEIL, BREAK_DISPERS, RESUME_CONVERGE, CUT_CROSS, RISE_BUILD, RISE_CRESCENDO,
    PHRASE_END, TRANSITION, ACCENT, AMBIENT_DROP, AMBIENT_BODY,
}

/** Pure scoring rules: compatibility first, never a forced sound. */
object SoundSelectionRulesV024 {
    /** Minimum final score for a cue to be scheduled. Under it, the director refuses and stays silent. */
    const val THRESHOLD = 0.56f

    /** Hard refusals (reason returned) — checked before any score. */
    fun hardRefusal(meta: SoundMeta, ctx: MusicalContextV024, intent: SoundIntent): String? {
        val s = meta.sound
        val bell = SoundTag.BELL in meta.tags
        val crystalline = SoundTag.CRYSTALLINE in meta.tags
        if (ctx.profile != MusicProfile.UNKNOWN && ctx.profile in meta.refused) {
            // At phrase end, the bell/crystalline refusal explains the generic-phrase-end rule first.
            if (intent == SoundIntent.PHRASE_END && (bell || crystalline)) {
                return "${s.label} : cloche / note cristalline refusée en fin de phrase sur « ${ctx.profile.label} » (pas un effet de fin de phrase générique)"
            }
            return "${s.label} : incompatible avec le profil « ${ctx.profile.label} »"
        }
        // Bells AND crystalline sounds (glass, crystal, orbital, celestial...) are both refused on
        // electronic and rock profiles: they are the "generic chime" colour these musics must not get.
        if (ctx.profile.electronic && (bell || crystalline)) return "${s.label} : cloche / note cristalline interdite sur un profil électronique"
        if (ctx.profile == MusicProfile.ROCK && (bell || crystalline)) return "${s.label} : cloche / note cristalline interdite sur un profil rock"
        if (intent == SoundIntent.PHRASE_END) {
            if (ctx.profile != MusicProfile.UNKNOWN && ctx.profile !in meta.phraseEndAllowed) {
                if (bell || crystalline) {
                    return "${s.label} : cloche / note cristalline refusée en fin de phrase sur « ${ctx.profile.label} » (pas un effet de fin de phrase générique)"
                }
                return "${s.label} : pas un effet de fin de phrase générique pour « ${ctx.profile.label} »"
            }
            if (bell || crystalline) {
                if (ctx.profile == MusicProfile.UNKNOWN) return "${s.label} : cloche / cristallin refusé en fin de phrase sans contexte identifié"
                if (ctx.voice) return "${s.label} : fin de phrase sous voix — pas de note mélodique"
            }
        }
        if (ctx.bassHeavy && (SoundTag.SUB in meta.tags || SoundTag.BASS in meta.tags)) {
            return "${s.label} : passage déjà chargé en basses (pas d'ajout grave automatique)"
        }
        if (ctx.bassHeavy && SoundTag.IMPACT in meta.tags && SoundTag.STRINGS in meta.tags) {
            return "${s.label} : impact orchestral lourd refusé sur un passage chargé en basses"
        }
        if (ctx.voice && SoundTag.VOICE_SENSITIVE in meta.tags) {
            return "${s.label} : risque de masquer la voix (son sensible à la bande vocale)"
        }
        if (ctx.voice && (ctx.profile.electronic || ctx.profile == MusicProfile.ROCK) && SoundTag.MELODIC in meta.tags) {
            return "${s.label} : note mélodique refusée sous voix sur un profil ${ctx.profile.label}"
        }
        if (ctx.calm && (SoundTag.IMPACT in meta.tags || SoundTag.SUB in meta.tags || SoundTag.RISER in meta.tags || SoundTag.GLITCH in meta.tags)) {
            return "${s.label} : effet trop marqué pour un passage calme"
        }
        return null
    }

    /** Compatibility score 0..1 of one sound with the musical context (independently of the event). */
    fun compatibility(meta: SoundMeta, ctx: MusicalContextV024, intent: SoundIntent): Float {
        val p = ctx.profile
        var score = when {
            p == MusicProfile.UNKNOWN -> if (SoundTag.BELL in meta.tags || SoundTag.HEAVY_BODY in meta.tags) 0.42f else 0.58f
            p in meta.affinity -> 0.93f
            p in meta.acceptable -> 0.72f
            p in meta.refused -> 0.08f
            else -> 0.42f
        }
        val tags = meta.tags
        if (ctx.voice) {
            if (SoundTag.VOICE_SENSITIVE in tags) score -= 0.30f
            if (SoundTag.MELODIC in tags) score -= 0.26f
            if (SoundTag.BRIGHT in tags) score -= 0.12f
            if (SoundTag.PAD in tags) score -= 0.05f
        }
        if (ctx.bassHeavy) {
            if (SoundTag.SUB in tags || SoundTag.BASS in tags) score -= 0.50f
            if (SoundTag.IMPACT in tags && SoundTag.STRINGS in tags) score -= 0.25f
            if (SoundTag.STRINGS in tags && SoundTag.MELODIC in tags) score -= 0.12f
        }
        if (ctx.dense) {
            if (SoundTag.PAD in tags) score -= 0.12f
            if (SoundTag.BELL in tags || SoundTag.CRYSTALLINE in tags) score -= 0.18f
            if (SoundTag.MELODIC in tags) score -= 0.12f
            if (SoundTag.HEAVY_BODY in tags) score -= 0.10f
        }
        if (ctx.bright && SoundTag.BRIGHT in tags) score -= 0.18f
        if (ctx.calm && (SoundTag.IMPACT in tags || SoundTag.SUB in tags || SoundTag.RISER in tags || SoundTag.WHOOSH in tags)) score -= 0.40f
        if (ctx.profile.electronic) {
            if (SoundTag.BELL in tags || SoundTag.CRYSTALLINE in tags) score -= 0.55f
            // An electronic texture is not added automatically to every electronic track: a small
            // penalty makes room for neutral / aquatic / air textures unless the role needs it.
            if (SoundTag.ELECTRONIC in tags) score -= 0.16f
            if (SoundTag.ORGANIC in tags && SoundTag.MELODIC in tags) score -= 0.18f
        }
        if (ctx.profile == MusicProfile.ROCK) {
            if (SoundTag.BELL in tags || SoundTag.CRYSTALLINE in tags) score -= 0.55f
            if (SoundTag.PAD in tags || SoundTag.ETHEREAL in tags) score -= 0.25f
            if (SoundTag.ELECTRONIC in tags && SoundTag.GLITCH in tags) score -= 0.25f
        }
        if (ctx.profile == MusicProfile.ORCHESTRAL) {
            if (SoundTag.GLITCH in tags || SoundTag.ARP in tags || SoundTag.PULSE in tags) score -= 0.35f
            if (SoundTag.ELECTRONIC in tags) score -= 0.18f
        }
        if (ctx.profile.acoustic && (SoundTag.ELECTRONIC in tags || SoundTag.GLITCH in tags)) score -= 0.38f
        if (ctx.profile == MusicProfile.AMBIENT && (SoundTag.IMPACT in tags || SoundTag.SUB in tags || SoundTag.PERCUSSIVE in tags)) score -= 0.30f
        if (intent == SoundIntent.PHRASE_END) {
            if (SoundTag.BELL in tags || SoundTag.CRYSTALLINE in tags) score -= 0.10f
            if (ctx.profile !in meta.phraseEndAllowed) score -= 0.30f
        }
        if (intent == SoundIntent.ACCENT && SoundTag.PERCUSSIVE !in tags) score -= 0.25f
        if (intent == SoundIntent.CUT_CROSS && SoundTag.WHOOSH !in tags && SoundTag.IMPACT !in tags) score -= 0.15f
        if (intent == SoundIntent.RISE_BUILD && SoundTag.RISER !in tags && SoundTag.STRINGS !in tags) score -= 0.20f
        return score.coerceIn(0f, 1f)
    }
}

/** Complete artistic metadata of the 59 v0.24 sounds (pure data, control thread). */
object SoundMetadataV024 {
    private val AFF = MusicProfile.entries.filter { it != MusicProfile.UNKNOWN }.toSet()

    private fun p(vararg ps: MusicProfile): Set<MusicProfile> = ps.toSet()
    private fun t(vararg ts: SoundTag): Set<SoundTag> = ts.toSet()

    private val CALM = p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC)
    private val ELEC = p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT)
    private val AQUATIC_REF = p(MusicProfile.ROCK)

    private fun m(
        s: StageSound, affinity: Set<MusicProfile>, acceptable: Set<MusicProfile>, refused: Set<MusicProfile>,
        tags: Set<SoundTag>, rarity: Float = 0.5f, phraseEnd: Set<MusicProfile> = emptySet(),
    ): Pair<StageSound, SoundMeta> = s to SoundMeta(s, affinity, acceptable, refused, tags, rarity, phraseEnd)

    private val table: Map<StageSound, SoundMeta> = listOf(
        // ---------------- Nature / aquatic
        m(StageSound.WATER_DROP, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), p(), t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.HEAVY_BODY), 0.35f, CALM + MusicProfile.AMBIENT),
        m(StageSound.WATER_PLOP_DEEP, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.HEAVY_BODY), 0.45f, CALM + MusicProfile.AMBIENT),
        m(StageSound.WATER_RIPPLE, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.TEXTURE), 0.35f),
        m(StageSound.GENTLE_WAVES, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.TEXTURE), 0.45f),
        m(StageSound.RAIN_FINE, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.TEXTURE), 0.5f),
        m(StageSound.RAIN_ON_LEAVES, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.TEXTURE), 0.55f),
        m(StageSound.WAVES_CALM, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AQUATIC, SoundTag.NATURE, SoundTag.TEXTURE), 0.5f),
        m(StageSound.WIND_LIGHT, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AIR, SoundTag.NATURE, SoundTag.TEXTURE), 0.5f),
        m(StageSound.WIND_IN_LEAVES, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ACOUSTIC_CALM), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), AQUATIC_REF, t(SoundTag.AIR, SoundTag.NATURE, SoundTag.TEXTURE), 0.55f),
        m(StageSound.DISTANT_BIRDS, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.NATURE, SoundTag.AQUATIC, SoundTag.MELODIC), 0.7f),
        m(StageSound.DISTANT_THUNDER, p(MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ACOUSTIC_CALM), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.NATURE, SoundTag.IMPACT, SoundTag.SUB, SoundTag.HEAVY_BODY), 0.65f),
        // ---------------- Aerial
        m(StageSound.ATMOSPHERIC_VEIL, p(MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ACOUSTIC_CALM), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.PAD, SoundTag.ETHEREAL, SoundTag.TEXTURE), 0.45f),
        m(StageSound.ETHEREAL_BREATH, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.PAD, SoundTag.ETHEREAL, SoundTag.VOICE_SENSITIVE), 0.45f),
        m(StageSound.ETHEREAL_HALO, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.PAD, SoundTag.ETHEREAL, SoundTag.VOICE_SENSITIVE), 0.55f),
        m(StageSound.CELESTIAL_RESONANCE, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.BELL, SoundTag.AIR, SoundTag.ETHEREAL, SoundTag.BRIGHT), 0.75f, CALM + MusicProfile.AMBIENT),
        m(StageSound.MIST, p(MusicProfile.AMBIENT, MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.TEXTURE), 0.4f),
        m(StageSound.HALO, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.PAD, SoundTag.ETHEREAL, SoundTag.VOICE_SENSITIVE), 0.55f),
        m(StageSound.REVERSE_RISE, p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.AMBIENT, MusicProfile.ROCK), CALM + MusicProfile.MELANCHOLIC, t(SoundTag.AIR, SoundTag.RISER, SoundTag.TEXTURE), 0.55f),
        m(StageSound.AIR_VEIL, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.ETHEREAL, SoundTag.TEXTURE), 0.45f),
        m(StageSound.SUSPENDED_RESONANCE, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.CRYSTALLINE, SoundTag.AIR, SoundTag.ETHEREAL, SoundTag.BRIGHT), 0.6f),
        m(StageSound.CELESTIAL_TEXTURE, p(MusicProfile.AMBIENT, MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ACOUSTIC_CALM), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.PAD, SoundTag.ETHEREAL), 0.6f),
        // ---------------- Crystalline / melodic
        m(StageSound.SOFT_BELL, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), p(MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), t(SoundTag.BELL, SoundTag.MELODIC, SoundTag.BRIGHT), 0.85f, CALM + MusicProfile.AMBIENT),
        m(StageSound.CRYSTAL_DROP, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), p(), t(SoundTag.AQUATIC, SoundTag.CRYSTALLINE, SoundTag.BRIGHT), 0.45f),
        m(StageSound.HARP_PLUCK, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), p(MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), t(SoundTag.HARP, SoundTag.MELODIC, SoundTag.BRIGHT), 0.8f, CALM + MusicProfile.AMBIENT),
        m(StageSound.GLASS_RESONANCE, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.CRYSTALLINE, SoundTag.BRIGHT, SoundTag.TEXTURE), 0.55f),
        m(StageSound.ETHEREAL_NOTES, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), p(MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), t(SoundTag.BELL, SoundTag.MELODIC, SoundTag.ETHEREAL, SoundTag.BRIGHT), 0.85f, CALM + MusicProfile.AMBIENT),
        m(StageSound.GLASS_HARP, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), p(MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), t(SoundTag.HARP, SoundTag.MELODIC, SoundTag.CRYSTALLINE), 0.8f, CALM + MusicProfile.AMBIENT),
        m(StageSound.CRYSTAL_NOTES, p(MusicProfile.AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.BELL, SoundTag.MELODIC, SoundTag.CRYSTALLINE, SoundTag.BRIGHT), 0.85f, CALM + MusicProfile.AMBIENT),
        // ---------------- Organic
        m(StageSound.BOWED_STRINGS, p(MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), t(SoundTag.STRINGS, SoundTag.MELODIC, SoundTag.ORGANIC), 0.5f, p(MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC)),
        m(StageSound.PLUCKED_STRING, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC), p(MusicProfile.AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.MELODIC, SoundTag.ORGANIC), 0.75f, CALM),
        m(StageSound.LOW_PIANO, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL), p(MusicProfile.AMBIENT), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.PIANO, SoundTag.MELODIC, SoundTag.ORGANIC, SoundTag.BASS), 0.7f),
        m(StageSound.SOFT_PERCUSSION, p(MusicProfile.ORCHESTRAL, MusicProfile.ACOUSTIC_CALM, MusicProfile.ROCK), p(MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ELECTRONIC_VOCAL), t(SoundTag.PERCUSSIVE, SoundTag.ORGANIC, SoundTag.IMPACT), 0.5f),
        m(StageSound.WOOD_RESONANCE, p(MusicProfile.ORCHESTRAL, MusicProfile.ACOUSTIC_CALM), p(MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT, MusicProfile.ROCK), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), t(SoundTag.PERCUSSIVE, SoundTag.ORGANIC), 0.6f),
        m(StageSound.ETHEREAL_PIANO, p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.AMBIENT, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.PIANO, SoundTag.MELODIC, SoundTag.ORGANIC, SoundTag.ETHEREAL), 0.7f, CALM),
        // ---------------- Electronic
        m(StageSound.ATMOSPHERIC_SYNTH, p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.AMBIENT, MusicProfile.ROCK), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL), t(SoundTag.PAD, SoundTag.ELECTRONIC, SoundTag.TEXTURE), 0.5f),
        m(StageSound.SOFT_PULSES, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ROCK, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT), t(SoundTag.PULSE, SoundTag.ELECTRONIC), 0.45f),
        m(StageSound.ARPEGGIO, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT), t(SoundTag.ARP, SoundTag.MELODIC, SoundTag.ELECTRONIC), 0.65f),
        m(StageSound.DIGITAL_SPARKLES, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.ROCK), t(SoundTag.ELECTRONIC, SoundTag.BRIGHT, SoundTag.TEXTURE), 0.5f),
        m(StageSound.METALLIC_RESONANCE, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ORCHESTRAL), p(MusicProfile.AMBIENT, MusicProfile.ROCK), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), t(SoundTag.BELL, SoundTag.ELECTRONIC, SoundTag.HEAVY_BODY), 0.65f),
        m(StageSound.HARMONIC_DRONE, p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ORCHESTRAL, MusicProfile.MELANCHOLIC), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ROCK), t(SoundTag.PAD, SoundTag.ELECTRONIC, SoundTag.BASS, SoundTag.TEXTURE), 0.6f),
        m(StageSound.DEEP_PULSES, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ROCK), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT), t(SoundTag.PULSE, SoundTag.ELECTRONIC, SoundTag.BASS, SoundTag.SUB), 0.55f),
        m(StageSound.ATMOSPHERIC_ARP, p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ELECTRONIC_VOCAL, MusicProfile.AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.ROCK), t(SoundTag.ARP, SoundTag.ELECTRONIC, SoundTag.MELODIC), 0.6f),
        m(StageSound.SUBTLE_GLITCH, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT, MusicProfile.ROCK), t(SoundTag.GLITCH, SoundTag.ELECTRONIC), 0.6f),
        // ---------------- Cinematic
        m(StageSound.CINEMATIC_IMPACT, p(MusicProfile.ORCHESTRAL, MusicProfile.ROCK), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), t(SoundTag.IMPACT, SoundTag.CINEMATIC, SoundTag.SUB, SoundTag.BASS, SoundTag.HEAVY_BODY), 0.7f),
        m(StageSound.SUB_DROP, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT), t(SoundTag.SUB, SoundTag.BASS, SoundTag.IMPACT, SoundTag.CINEMATIC), 0.7f),
        m(StageSound.WHOOSH, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), t(SoundTag.WHOOSH, SoundTag.CINEMATIC, SoundTag.TEXTURE), 0.35f),
        m(StageSound.CINEMATIC_SWELL, p(MusicProfile.ORCHESTRAL, MusicProfile.ROCK), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.MELANCHOLIC), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.AMBIENT), t(SoundTag.STRINGS, SoundTag.CINEMATIC, SoundTag.MELODIC, SoundTag.RISER), 0.5f),
        m(StageSound.RISER, p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), p(MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), t(SoundTag.RISER, SoundTag.CINEMATIC, SoundTag.TEXTURE), 0.45f),
        m(StageSound.REVERSE_IMPACT, p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), t(SoundTag.IMPACT, SoundTag.CINEMATIC, SoundTag.HEAVY_BODY), 0.6f),
        m(StageSound.STINGER, p(MusicProfile.ORCHESTRAL, MusicProfile.ROCK), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), t(SoundTag.STRINGS, SoundTag.CINEMATIC, SoundTag.MELODIC), 0.65f),
        m(StageSound.DEEP_RESONANCE, p(MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT), p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.ROCK), t(SoundTag.STRINGS, SoundTag.CINEMATIC, SoundTag.BASS, SoundTag.HEAVY_BODY), 0.65f, p(MusicProfile.ORCHESTRAL, MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_AMBIENT)),
        m(StageSound.CINEMATIC_END, p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK, MusicProfile.ELECTRONIC_VOCAL), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC, MusicProfile.AMBIENT), t(SoundTag.PAD, SoundTag.CINEMATIC, SoundTag.HEAVY_BODY), 0.6f, p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK)),
        // ---------------- Abstract / spatial
        m(StageSound.PARTICLES, p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.MELANCHOLIC, MusicProfile.ORCHESTRAL), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ROCK), t(SoundTag.ABSTRACT, SoundTag.ELECTRONIC, SoundTag.BRIGHT, SoundTag.TEXTURE), 0.55f),
        m(StageSound.CIRCULAR_RESONANCE, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ORCHESTRAL, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.ELECTRONIC_VOCAL, MusicProfile.ROCK), t(SoundTag.BELL, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.7f, p(MusicProfile.AMBIENT)),
        m(StageSound.HARMONIC_WAVES, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ORCHESTRAL), p(MusicProfile.ELECTRONIC_DENSE, MusicProfile.MELANCHOLIC), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ROCK), t(SoundTag.PAD, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.5f),
        m(StageSound.RECEDING_PULSES, p(MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ELECTRONIC_DENSE, MusicProfile.AMBIENT), p(MusicProfile.MELANCHOLIC), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL, MusicProfile.ROCK), t(SoundTag.PULSE, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.55f),
        m(StageSound.SPHERICAL_PROPAGATION, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.ACOUSTIC_CALM, MusicProfile.MELANCHOLIC), p(MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE, MusicProfile.ROCK), p(), t(SoundTag.AQUATIC, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.45f),
        m(StageSound.ORBITAL_RESONANCE, p(MusicProfile.AMBIENT, MusicProfile.ELECTRONIC_AMBIENT, MusicProfile.MELANCHOLIC), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.CRYSTALLINE, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.55f),
        m(StageSound.DIFFUSE_CLOUD, p(MusicProfile.AMBIENT, MusicProfile.MELANCHOLIC, MusicProfile.ELECTRONIC_AMBIENT), p(MusicProfile.ACOUSTIC_CALM, MusicProfile.ORCHESTRAL, MusicProfile.ELECTRONIC_DENSE), p(MusicProfile.ROCK), t(SoundTag.AIR, SoundTag.ABSTRACT, SoundTag.TEXTURE), 0.5f),
    ).toMap()

    fun meta(sound: StageSound): SoundMeta = table[sound] ?: SoundMeta(
        sound, setOf(MusicProfile.AMBIENT), emptySet(),
        if (sound.family == SoundFamily.CRYSTALLINE) ELEC else emptySet(),
        setOf(SoundTag.TEXTURE), 0.6f, emptySet(),
    )

    val size: Int get() = table.size
    fun all(): Collection<SoundMeta> = table.values
}
