/*
 * Sonic Sphere v0.5 — pont local entre les 7 pages HTML Plasma et le moteur natif.
 * v0.5 : mini-lecteur « NOW PLAYING » injecte sur home.html (sans modifier les pages),
 * rendu limite en frequence (30 FPS en lecture, 8 FPS au repos, 0 en arriere-plan).
 *
 * - Aucune ressource externe, aucun texte marketing code en dur a l'ecran :
 *   l'affichage est reconcilie avec l'etat reel du moteur (window.Sonic.applyState)
 *   et les mesures audio reelles (window.Sonic.applyAudio, ~15 Hz).
 * - Tous les clics des controles mappes sont interceptes en phase de capture
 *   (document, capture=true) : le script d'origine de la page ne s'execute pas
 *   pour ces controles, puis l'etat natif revient et reecrit le DOM.
 * - Les canvas d'origine sont clones : les boucles de dessin synthetiques des
 *   pages s'executent sur des canvas detaches (neutralises) et le pont dessine
 *   avec le spectre, le niveau RMS/peak et les onsets reels.
 */
(function () {
  'use strict';
  var NB = window.SonicBridge;
  var S = null;
  var A = { spectrum: [], waveform: [], rms: 0, peak: 0, beat: 0 };
  var fg = true;              // page visible and app in foreground (window.Sonic.setForeground)
  var lastStateJson = '';     // applyState ignores identical state pushes
  var lowQuality = false;     // adaptive canvas quality (set when a draw costs more than 8 ms)

  function post(kind, arg) {
    try { if (NB) NB.post(String(kind), arg == null ? '' : String(arg)); }
    catch (e) { console.warn('SonicBridge.post', e); }
  }
  function $(id) { return document.getElementById(id); }
  function qsa(sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); }
  function clamp(v, a, b) { v = +v; if (!isFinite(v)) v = a; return Math.max(a, Math.min(b, v)); }
  function findSection(text) {
    var secs = qsa('section');
    for (var i = 0; i < secs.length; i++) {
      if ((secs[i].textContent || '').indexOf(text) >= 0) return secs[i];
    }
    return null;
  }

  var page = 'unknown';
  if ($('settings-root')) page = 'settings';
  else if ($('wCanvas')) page = 'widget';
  else if ($('visCanvas')) page = 'visualizer';
  else if ($('preset-badge')) page = 'presets';
  else if (document.querySelector('.dsp-toggle')) page = 'studio';
  else if ($('preview-title')) page = 'modes';
  else if ($('plasmaCanvas')) page = 'home';

  // Real engine accent keys -> HTML palette (same four identities as the Settings page).
  var PALETTES = {
    nebula: { name: 'ULTRAVIOLET', p: '#C084FC', s: '#F472B6', g: 'rgba(168, 85, 247, 0.24)', soft: 'rgba(244, 114, 182, 0.09)' },
    azure: { name: 'COBALT & ICE', p: '#38BDF8', s: '#E0F2FE', g: 'rgba(56, 189, 248, 0.24)', soft: 'rgba(224, 242, 254, 0.08)' },
    ember: { name: 'AMBER TITANIUM', p: '#F59E0B', s: '#E2E8F0', g: 'rgba(245, 158, 11, 0.22)', soft: 'rgba(226, 232, 240, 0.07)' },
    cyan: { name: 'ABYSSAL CYAN', p: '#57F1DB', s: '#9CD1C6', g: 'rgba(87, 241, 219, 0.22)', soft: 'rgba(156, 209, 198, 0.08)' }
  };
  var NAME_TO_ACCENT = { 'ULTRAVIOLET': 'nebula', 'COBALT & ICE': 'azure', 'AMBER TITANIUM': 'ember', 'ABYSSAL CYAN': 'cyan' };

  var CODE_MODES = { SPATIAL_3D: '3D', MOTION_4D: '4D', ORBIT_8D: '8D', MULTILAYER_16D: '16D', IMMERSIVE_360: '360' };
  var MODE_LABELS = { '3D': '3D Spatial', '4D': '4D Motion', '8D': '8D Orbit', '16D': '16D Multilayer', '360': '360 Field' };
  var PRESET_IDS = { Music: 'ap_music', Cinema: 'ap_cinema', Gaming: 'ap_gaming', Night: 'ap_night' };
  var VISUAL_KEYS = { plasma: 'sonic_core', particles: 'particles', bars: 'spectrum', rings: 'orbital', waveform: 'waveform', neural: 'neural' };

  function styleOfVisual(v) {
    if (v === 'particles') return 'particles';
    if (v === 'neural') return 'neural';
    if (v === 'spectrum') return 'bars';
    if (v === 'waveform') return 'waveform';
    if (v === 'orbital') return 'rings';
    return 'plasma';
  }
  function dspOn(kind) {
    if (!S) return false;
    if (kind === 'bass') return !!S.bassOn;
    if (kind === 'widener') return !!S.widener;
    if (kind === 'warmth') return !!S.warmth;
    return !!S.clarityOn;
  }
  function palette() { return PALETTES[(S && S.accent) || 'azure'] || PALETTES.azure; }
  function signed(v) { v = Math.round(+v || 0); return (v > 0 ? '+' : '') + v; }
  function fmtDb(v) { v = +v || 0; return (v >= 0 ? '+' : '') + v.toFixed(1) + ' dB'; }
  // BPM is shown only when SMART's tempo confidence is sufficient (>= 0.60).
  function tempoKnown(s) { return !!(s && s.playing && !s.bypass && s.tempoConfidence >= 0.6 && s.tempoBpm >= 40); }
  function statusOf(s) {
    if (!s.playing) return 'STANDBY';
    if (s.bypass) return 'BYPASS';
    return tempoKnown(s) ? (Math.round(s.tempoBpm) + ' BPM') : 'LIVE';
  }
  function applyAccent(key) {
    var pal = PALETTES[key] || PALETTES.azure;
    var st = document.documentElement.style;
    st.setProperty('--p-primary', pal.p);
    st.setProperty('--p-secondary', pal.s);
    st.setProperty('--p-glow', pal.g);
    st.setProperty('--p-glow-soft', pal.soft);
  }

  // ------------------------------------------------------------------ rendering per page
  var home = null, studioEls = {}, setEls = null, presetEls = {};

  function renderHome(s) {
    if (!home || !home.powerBtn) return;
    var on = !s.bypass;
    home.powerBtn.className = 'core-orb-' + (on ? 'on' : 'off') + ' absolute z-20 w-20 h-20 rounded-full border-2 flex flex-col items-center justify-center gap-0.5 transition-transform active:scale-95 cursor-pointer';
    home.powerBtn.setAttribute('aria-pressed', String(on));
    if (home.powerIcon) home.powerIcon.className = 'material-symbols-outlined text-[26px] ' + (on ? 'text-dark-on-surface' : 'text-dark-on-surface-variant');
    if (home.powerLabel) {
      home.powerLabel.className = 'font-mono text-mono-sm font-medium ' + (on ? 'text-dark-on-surface' : 'text-dark-on-surface-variant') + ' uppercase tracking-widest';
      home.powerLabel.textContent = on ? 'ON' : 'OFF';
    }
    if (home.status) home.status.textContent = statusOf(s);
    if (home.liveDot) home.liveDot.className = (on && s.playing) ? 'w-2 h-2 rounded-full accent-dot shrink-0' : 'w-2 h-2 rounded-full bg-dark-outline shrink-0';
    if (home.headerSub) {
      home.headerSub.textContent = '48 KHZ · ' + (s.playing ? (s.bypass ? 'BYPASS' : (tempoKnown(s) ? 'BEAT SYNC' : 'LIVE')) : 'STANDBY');
    }
    if (home.modeTitle) home.modeTitle.textContent = s.modeName || '';
    var code = CODE_MODES[s.mode] || null;
    qsa('.mode-btn').forEach(function (b) {
      var active = code && b.dataset.mode === MODE_LABELS[code];
      b.className = active
        ? 'mode-btn min-h-10 rounded-md accent-pill-active border font-mono text-mono-sm font-medium'
        : 'mode-btn min-h-10 rounded-md sober-panel border font-mono text-mono-sm font-medium text-dark-on-surface-variant';
    });
    if (home.presetName) home.presetName.textContent = s.presetLabel || '—';
    var smart = !!s.smart;
    if (home.smartBtn) home.smartBtn.setAttribute('aria-pressed', String(smart));
    if (home.smartBtn) home.smartBtn.title = s.smartDecision || '';
    if (home.smartState) {
      home.smartState.textContent = smart ? 'Adapting' : 'Standby';
      home.smartState.className = smart ? 'font-display text-title-md accent-rose block' : 'font-display text-title-md text-dark-on-surface-variant block';
    }
    if (home.smartIcon) home.smartIcon.className = smart ? 'material-symbols-outlined accent-rose text-[20px] shrink-0' : 'material-symbols-outlined text-dark-on-surface-variant text-[20px] shrink-0';
    if (home.cols && home.cols.length === 3) {
      var labels = [ signed(s.quickBass) + 'dB', Math.round(clamp(s.quickClarity, 0, 1) * 100) + '%', Math.round(clamp(s.quickSpace, 0, 1) * 100) + '%' ];
      var widths = [ clamp(s.quickBass / 12, 0, 1) * 100, clamp(s.quickClarity, 0, 1) * 100, clamp(s.quickSpace, 0, 1) * 100 ];
      var names = ['bass', 'clarity', 'space'];
      home.cols.forEach(function (col, i) {
        col.dataset.sonicTone = names[i];
        col.style.cursor = 'pointer';
        col.title = 'Appuyer pour ajuster ' + names[i] + ' (traitement DSP réel)';
        var row = col.children[0], track = col.children[1];
        var valEl = row && row.children[1];
        var fill = track && track.children[0];
        if (valEl) valEl.textContent = labels[i];
        if (fill) fill.style.width = widths[i].toFixed(0) + '%';
      });
    }
    if (home.lowEnd) home.lowEnd.textContent = fmtDb(s.quickBass);
    if (home.harm) home.harm.textContent = (s.layersCount || 0) + ' WAVE' + ((s.layersCount || 0) === 1 ? '' : 'S');
    renderMusicBar(s);
  }

  // ------------------------------------------------------------------ mini player injected on home.html
  // Injected by the bridge (no HTML page is modified, no new page is created).
  var musicEls = null;
  function fmtTime(ms) {
    var t = Math.max(0, Math.floor((+ms || 0) / 1000));
    var m = Math.floor(t / 60), sec = t % 60;
    return m + ':' + (sec < 10 ? '0' : '') + sec;
  }
  function buildMusicBar() {
    var header = document.querySelector('header');
    if (!header || !header.parentNode || $('sonic-music-bar')) return;
    var bar = document.createElement('div');
    bar.id = 'sonic-music-bar';
    bar.className = 'relative z-20 mx-page-margin mt-gutter-xs sober-panel rounded-lg border px-gutter-md py-2 flex flex-col gap-1';
    bar.style.display = 'none';
    bar.innerHTML =
      '<div class="flex items-center gap-gutter-sm">' +
        '<div class="flex items-center gap-1 shrink-0">' +
          '<button id="sm-prev" type="button" aria-label="Morceau precedent" class="w-7 h-7 rounded-md sober-panel border flex items-center justify-center text-dark-on-surface-variant"><span class="material-symbols-outlined text-[18px]">skip_previous</span></button>' +
          '<button id="sm-play" type="button" aria-label="Lecture / pause" class="w-8 h-8 rounded-md sober-panel border flex items-center justify-center"><span id="sm-play-icon" class="material-symbols-outlined text-[20px]">play_arrow</span></button>' +
          '<button id="sm-next" type="button" aria-label="Morceau suivant" class="w-7 h-7 rounded-md sober-panel border flex items-center justify-center text-dark-on-surface-variant"><span class="material-symbols-outlined text-[18px]">skip_next</span></button>' +
        '</div>' +
        '<div id="sm-title-wrap" class="min-w-0 flex-1 cursor-pointer" title="Ouvrir la bibliotheque musique">' +
          '<div id="sm-title" class="font-body text-body-sm font-medium text-dark-on-surface truncate">-</div>' +
          '<div id="sm-sub" class="font-mono text-label-sm text-dark-on-surface-variant truncate">-</div>' +
        '</div>' +
        '<div id="sm-time" class="font-mono text-label-sm text-dark-on-surface-variant tabular-nums shrink-0">0:00</div>' +
        '<button id="sm-lib" type="button" aria-label="Bibliotheque musique" class="w-7 h-7 rounded-md sober-panel border flex items-center justify-center text-dark-on-surface-variant shrink-0"><span class="material-symbols-outlined text-[18px]">library_music</span></button>' +
      '</div>' +
      '<div id="sm-progress" class="h-1.5 rounded-full bg-dark-surface overflow-hidden cursor-pointer" title="Position de lecture"><div id="sm-fill" class="h-full w-0 rounded-full accent-fill"></div></div>';
    header.parentNode.insertBefore(bar, header.nextSibling);
    musicEls = {
      bar: bar, playIcon: $('sm-play-icon'), title: $('sm-title'), sub: $('sm-sub'), time: $('sm-time'),
      fill: $('sm-fill'), progress: $('sm-progress'), playBtn: $('sm-play')
    };
  }
  function renderMusicBar(s) {
    if (!musicEls) return;
    // Always shown on home. With an empty library this bar is the only entry point to import
    // music, so hiding it (previous behaviour) left a fresh install with no way to reach the library.
    musicEls.bar.style.display = '';
    var hasTrack = !!s.musicActive;
    musicEls.title.textContent = s.musicTitle || (s.libraryCount ? 'Choisir un morceau' : 'Importer de la musique');
    var sub = '';
    if (hasTrack) {
      sub = s.musicArtist || '';
      if ((s.musicQueueSize || 0) > 0) sub = (sub ? sub + ' · ' : '') + ((s.musicIndex || 0) + 1) + '/' + s.musicQueueSize;
      if (s.musicRepeat === 'one') sub += ' · R1'; else if (s.musicRepeat === 'all') sub += ' · R∞';
      if (s.musicShuffle) sub += ' · ALÉA';
      if (s.abLoudnessMatch) sub += ' · A/B ⚖';
    } else {
      var count = s.libraryCount || 0;
      sub = count > 0 ? (count + (count > 1 ? ' morceaux' : ' morceau') + ' · appuyer pour choisir') : 'Appuyer pour importer';
    }
    if (s.musicError) sub = '⚠ ' + s.musicError;
    musicEls.sub.textContent = sub || (s.musicImporting ? 'Import en cours…' : 'Prêt');
    musicEls.playIcon.textContent = s.musicPlaying ? 'pause' : 'play_arrow';
    musicEls.playBtn.className = 'w-8 h-8 rounded-md ' + (s.musicPlaying ? 'accent-pill-active' : 'sober-panel') + ' border flex items-center justify-center';
    musicEls.time.style.display = hasTrack ? '' : 'none';
    musicEls.progress.style.display = hasTrack ? '' : 'none';
    musicEls.time.textContent = fmtTime(s.musicPositionMs) + ' / ' + fmtTime(s.musicDurationMs);
    var dur = +s.musicDurationMs || 0, pos = +s.musicPositionMs || 0;
    musicEls.fill.style.width = (dur > 0 ? clamp(pos / dur, 0, 1) * 100 : 0).toFixed(1) + '%';
  }
  if (page === 'home') buildMusicBar();

  function renderModes(s) {
    var badge = $('modes-active-badge');
    if (!badge) return;
    var code = CODE_MODES[s.mode] || null;
    var activeCard = null;
    qsa('.mode-card').forEach(function (c) {
      var active = !!(code && c.dataset.code === code);
      if (active) activeCard = c;
      c.className = 'mode-card ' + (active ? 'sober-panel-active' : 'sober-panel') + ' rounded-lg border p-gutter-md flex items-center justify-between gap-gutter-sm text-left cursor-pointer';
      var st = c.querySelector('.mode-status');
      if (st) {
        st.textContent = active ? 'ACTIVE' : 'SELECT';
        st.className = 'mode-status font-mono text-label-sm ' + (active ? 'accent-rose' : 'text-dark-on-surface-variant') + ' uppercase shrink-0';
      }
    });
    var pTitle = $('preview-title'), pDesc = $('preview-desc');
    if (activeCard) {
      badge.textContent = (activeCard.dataset.code || '') + ' ACTIVE';
      if (pTitle) pTitle.textContent = activeCard.dataset.title || '';
      if (pDesc) pDesc.textContent = activeCard.dataset.desc || '';
    } else {
      badge.textContent = String(s.modeName || '').toUpperCase();
      if (pTitle) pTitle.textContent = s.modeName || '';
      if (pDesc) pDesc.textContent = 'Mode actif hors des cinq cartes Plasma. Catalogue complet : appui long sur le logo → Modes.';
    }
  }

  function renderStudio(s) {
    var ab = $('ab-btn');
    if (ab) ab.textContent = s.bypass ? 'A · ORIGINAL' : 'B · TRAITÉ';
    if (!studioEls.eqSec) studioEls.eqSec = findSection('5-BAND HARMONIC EQ');
    if (studioEls.eqSec) {
      var cols = qsa('.grid-cols-5 > div', studioEls.eqSec).slice(0, 5);
      cols.forEach(function (col, i) {
        col.dataset.sonicEq = String(i);
        col.style.cursor = 'pointer';
        col.title = 'Appuyer : +1 dB (cycle de -9 à +9 dB) — EQ réel 10 bandes';
        var g = clamp((s.studioEq || [])[i] || 0, -9, 9);
        var valEl = col.children[0], track = col.children[1];
        var fill = track && track.children[0];
        if (valEl) {
          valEl.textContent = signed(g);
          valEl.className = 'font-mono text-label-sm ' + (g === 0 ? 'accent-rose' : 'accent-text') + ' tabular-nums';
        }
        if (fill) fill.style.height = (clamp((g + 9) / 18, 0.04, 1) * 100).toFixed(1) + '%';
      });
    }
    var toggles = qsa('.dsp-toggle');
    ['bass', 'widener', 'warmth', 'clarity'].forEach(function (kind, i) {
      var el = toggles[i];
      if (!el) return;
      el.dataset.sonicDsp = kind;
      var on = dspOn(kind);
      el.className = 'dsp-toggle ' + (on ? 'dsp-on' : 'sober-panel') + ' rounded-lg border p-gutter-md flex items-center justify-between gap-gutter-sm text-left cursor-pointer';
      var badge = el.querySelector('.dsp-badge');
      if (badge) {
        badge.textContent = on ? 'ON' : 'OFF';
        badge.className = 'dsp-badge font-mono text-mono-sm font-medium ' + (on ? 'accent-rose' : 'text-dark-on-surface-variant') + ' uppercase';
      }
    });
  }

  function renderPresets(s) {
    var badge = $('preset-badge');
    if (!badge) return;
    var nameById = {};
    Object.keys(PRESET_IDS).forEach(function (n) { nameById[PRESET_IDS[n]] = n; });
    qsa('.preset-card').forEach(function (c) {
      if (c.dataset.custom === '1') return;
      var id = PRESET_IDS[c.dataset.name];
      if (!id) return;
      var active = s.profileId === id;
      c.className = 'preset-card ' + (active ? 'sober-panel-active' : 'sober-panel') + ' rounded-lg border p-gutter-md flex flex-col gap-gutter-xs text-left cursor-pointer';
      var tag = c.querySelector('.preset-tag');
      if (tag) {
        tag.textContent = active ? 'ACTIVE' : 'LOAD';
        tag.className = 'preset-tag font-mono text-label-sm ' + (active ? 'accent-rose' : 'text-dark-on-surface-variant') + ' uppercase';
      }
    });
    var activeName = s.profileId ? (nameById[s.profileId] || s.profileName || s.modeName) : (s.profileName || s.modeName || 'AUCUN');
    badge.textContent = String(activeName || '').toUpperCase();
    if (!presetEls.sec) presetEls.sec = findSection('CUSTOM SAVED');
    if (!presetEls.sec) return;
    // Remove the two fictional example cards and any previously generated custom cards.
    qsa('.preset-card', presetEls.sec).forEach(function (c) {
      if (c.dataset.custom === '1' || !PRESET_IDS[c.dataset.name]) c.remove();
    });
    var list = s.customPresets || [];
    list.forEach(function (p) {
      var active = s.profileId === p.id;
      var btn = document.createElement('button');
      btn.type = 'button';
      btn.dataset.custom = '1';
      btn.dataset.id = p.id;
      btn.className = 'preset-card ' + (active ? 'sober-panel-active' : 'sober-panel') + ' rounded-lg border p-gutter-md flex items-center justify-between gap-gutter-sm text-left cursor-pointer';
      var left = document.createElement('div');
      var t = document.createElement('span');
      t.className = 'font-display text-title-md text-dark-on-surface block';
      t.textContent = p.name || '';
      var d = document.createElement('span');
      d.className = 'font-body text-body-sm font-normal text-dark-on-surface-variant block';
      d.textContent = p.detail || '';
      left.appendChild(t);
      left.appendChild(d);
      var tag = document.createElement('span');
      tag.className = 'preset-tag font-mono text-label-sm ' + (active ? 'accent-rose' : 'text-dark-on-surface-variant') + ' uppercase';
      tag.textContent = active ? 'ACTIVE' : 'LOAD';
      btn.appendChild(left);
      btn.appendChild(tag);
      presetEls.sec.appendChild(btn);
    });
  }

  function renderVisualizer(s) {
    var style = styleOfVisual(s.visual);
    qsa('.vis-btn').forEach(function (b) {
      var active = b.dataset.style === style;
      b.className = 'vis-btn min-h-10 rounded-md ' + (active ? 'sober-pill-active' : 'sober-panel') + ' border font-mono text-mono-sm font-medium' + (active ? '' : ' text-dark-on-surface-variant');
      if (active) {
        var t = $('vis-title');
        if (t) t.textContent = b.dataset.label || '';
      }
    });
  }

  function renderWidget(s) {
    var p = $('w-power');
    if (!p) return;
    var on = !s.bypass;
    p.setAttribute('aria-pressed', String(on));
    p.className = (on ? 'power-on' : 'power-off') + ' min-h-8 px-gutter-md rounded-full flex items-center gap-gutter-xs font-mono text-mono-sm font-medium uppercase cursor-pointer transition-transform active:scale-95';
    var lbl = $('w-power-lbl');
    if (lbl) lbl.textContent = on ? 'ON' : 'OFF';
    var pal = palette();
    var dot = $('w-dot');
    if (dot) dot.style.backgroundColor = on ? pal.s : '#6B7280';
    var modeEl = $('w-mode');
    if (modeEl) modeEl.textContent = s.modeName || '';
    var presetEl = $('w-preset');
    if (presetEl) {
      if (s.musicActive && s.musicTitle) {
        presetEl.textContent = s.musicTitle + (s.musicPlaying ? ' ▶' : '');
      } else {
        var t = tempoKnown(s) ? (' · ' + Math.round(s.tempoBpm) + ' BPM') : '';
        presetEl.textContent = (s.presetLabel || s.modeName || '') + t;
      }
    }
    var smart = $('w-smart');
    if (smart) {
      smart.setAttribute('aria-pressed', String(!!s.smart));
      smart.className = (s.smart ? 'widget-pill-active' : 'widget-pill') + ' min-h-9 px-gutter-sm rounded-lg border flex items-center gap-1 font-mono text-label-sm uppercase cursor-pointer shrink-0' + (s.smart ? '' : ' text-dark-on-surface-variant');
    }
    var code = CODE_MODES[s.mode] || null;
    qsa('.w-mode-btn').forEach(function (b) {
      var active = code && b.dataset.mode === MODE_LABELS[code];
      b.className = 'w-mode-btn min-h-8 rounded-md ' + (active ? 'widget-pill-active' : 'widget-pill') + ' border font-mono text-label-sm cursor-pointer' + (active ? '' : ' text-dark-on-surface-variant');
    });
  }

  var mq = window.matchMedia ? window.matchMedia('(prefers-color-scheme: light)') : null;
  function renderSettings(s) {
    if (!setEls) {
      setEls = {
        root: $('settings-root'), title: $('st-title'), langActive: $('st-lang-active'),
        themeLbl: $('st-theme-label'), colorLbl: $('st-color-label'), engineLbl: $('st-engine-label'),
        colorName: $('st-color-name'), langs: qsa('.lang-btn'), themes: qsa('.theme-btn'),
        colors: qsa('.color-btn'), engs: qsa('.eng-toggle')
      };
    }
    if (!setEls.root) return;
    var langBtn = setEls.langs.filter(function (b) { return b.dataset.lang === s.uiLang; })[0] || setEls.langs[0];
    setEls.langs.forEach(function (b) {
      var on = b === langBtn;
      b.className = 'lang-btn min-h-11 rounded-lg ' + (on ? 'sober-pill-active' : 'sober-panel') + ' border px-gutter-md flex items-center justify-between font-body text-body-md' + (on ? ' font-medium' : '') + ' cursor-pointer';
    });
    if (langBtn && langBtn.dataset) {
      if (setEls.langActive) setEls.langActive.textContent = langBtn.dataset.label || '';
      if (setEls.title) setEls.title.textContent = langBtn.dataset.title || '';
      if (setEls.themeLbl) setEls.themeLbl.textContent = langBtn.dataset.themeLbl || '';
      if (setEls.colorLbl) setEls.colorLbl.textContent = langBtn.dataset.colorLbl || '';
      if (setEls.engineLbl) setEls.engineLbl.textContent = langBtn.dataset.engineLbl || '';
    }
    var themeBtn = setEls.themes.filter(function (b) { return b.dataset.theme === s.uiTheme; })[0] || setEls.themes[0];
    setEls.themes.forEach(function (b) {
      var on = b === themeBtn;
      b.className = 'theme-btn min-h-11 rounded-lg ' + (on ? 'sober-pill-active' : 'sober-panel') + ' border flex items-center justify-center gap-gutter-xs font-mono text-mono-sm font-medium cursor-pointer';
    });
    var sysLight = !!(mq && mq.matches);
    var light = s.uiTheme === 'light' || (s.uiTheme === 'system' && sysLight);
    if (light) setEls.root.classList.add('theme-light'); else setEls.root.classList.remove('theme-light');
    var pal = palette();
    setEls.colors.forEach(function (b) {
      var on = b.dataset.name === pal.name;
      b.className = 'color-btn ' + (on ? 'sober-pill-active' : 'sober-panel') + ' rounded-lg border p-gutter-md flex items-center gap-gutter-sm text-left cursor-pointer';
    });
    if (setEls.colorName) setEls.colorName.textContent = pal.name;
    var states = [!!s.rhythmSync, !!s.btDetect];
    setEls.engs.forEach(function (b, i) {
      var st = b.querySelector('.eng-state');
      if (!st) return;
      var on = states[i];
      st.textContent = on ? 'ON' : 'OFF';
      st.className = 'eng-state font-mono text-mono-sm font-medium ' + (on ? 'accent-rose' : 'muted-text') + ' uppercase';
    });
  }
  if (mq) {
    var onScheme = function () { if (S) render(); };
    if (mq.addEventListener) mq.addEventListener('change', onScheme);
    else if (mq.addListener) mq.addListener(onScheme);
  }

  function updateHeaderStatus(s) {
    var text = '48 KHZ · ' + (s.playing ? (s.bypass ? 'BYPASS' : (tempoKnown(s) ? 'BEAT SYNC' : 'LIVE')) : 'STANDBY');
    qsa('header p').forEach(function (p) {
      if (/48\s*KHZ/i.test(p.textContent || '')) p.textContent = text;
    });
  }

  function render() {
    if (!S) return;
    try {
      if (page === 'home') renderHome(S);
      else if (page === 'modes') renderModes(S);
      else if (page === 'studio') renderStudio(S);
      else if (page === 'presets') renderPresets(S);
      else if (page === 'visualizer') renderVisualizer(S);
      else if (page === 'widget') renderWidget(S);
      else if (page === 'settings') renderSettings(S);
      updateHeaderStatus(S);
      renderOutputControls(S);
    } catch (e) { console.warn('render ' + page, e); }
  }

  window.Sonic = {
    applyState: function (json) {
      try {
        var raw = typeof json === 'string' ? json : JSON.stringify(json);
        if (raw === lastStateJson) return; // unchanged state: no DOM work
        lastStateJson = raw;
        S = typeof json === 'string' ? JSON.parse(json) : json;
        if (S) { applyAccent(S.accent); render(); }
      } catch (e) { console.warn('applyState', e); }
    },
    applyAudio: function (json) {
      if (!fg) return; // no audio polling work while hidden
      try {
        var o = typeof json === 'string' ? JSON.parse(json) : json;
        if (o) { A = o; A.recvAtMs = (window.performance && performance.now) ? performance.now() : Date.now(); }
      } catch (e) { /* ignore malformed frame */ }
    },
    // Native lifecycle: stops the animation loop and the audio-frame work in background / when a sheet covers the page.
    setForeground: function (on) {
      fg = !!on;
      if (fg) {
        lastNow = 0; lastFrameAt = 0;
        if (!rafId) rafId = window.requestAnimationFrame(frame);
      } else if (rafId) {
        window.cancelAnimationFrame(rafId);
        rafId = 0;
      }
    }
  };

  // ------------------------------------------------------------------ controls (document capture phase)
  document.addEventListener('click', function (ev) {
    var t = ev.target;
    if (!t || !t.closest) return;
    var el, kind, i;
    function take() { ev.preventDefault(); ev.stopPropagation(); }
    // Settings is reachable from every page, even before the first state push.
    if ((el = t.closest('a[href][aria-label="Settings"], button[aria-label="Settings"]'))) {
      take();
      try { if (NB && NB.nav) NB.nav('settings.html'); else post('nav', 'settings.html'); } catch (e) { post('nav', 'settings.html'); }
      return;
    }
    if ((el = t.closest('[data-sonic-back]'))) {
      take();
      try { if (NB && NB.back) NB.back(); else if (NB && NB.nav) NB.nav('home.html'); } catch (e) { post('nav', 'home.html'); }
      return;
    }
    var a = t.closest('a[href]');
    if (a) {
      var href = a.getAttribute('href') || '';
      if (href.charAt(0) === '#') return;
      ev.preventDefault();
      ev.stopPropagation();
      try { if (NB && NB.nav) NB.nav(href); else post('nav', href); } catch (e) { post('nav', href); }
      return;
    }
    if (!S) return;
    if ((el = t.closest('[data-sonic-act]'))) {
      take();
      var act = el.dataset.sonicAct;
      if (act === 'volDown') post('volumeStep', '-5');
      else if (act === 'volUp') post('volumeStep', '5');
      else if (act === 'volMute') post('volumeMute', S.volumeMuted ? 'off' : 'on');
      else if (act === 'normCycle') post('normMode', S.normMode === 'OFF' ? 'TRACK' : (S.normMode === 'TRACK' ? 'SMART' : 'OFF'));
      else if (act === 'normPrev' || act === 'normNext') {
        var order = ['OFF', 'TRACK', 'SMART'];
        var idx = order.indexOf(S.normMode || 'OFF');
        idx = (idx + (act === 'normNext' ? 1 : 2)) % 3;
        post('normMode', order[idx]);
      } else if (act === 'peakToggle') post('normPeak', S.normPeakProtection ? 'off' : 'on');
      return;
    }
    if ((el = t.closest('[data-sonic-norm]'))) { take(); post('normMode', el.dataset.sonicNorm || 'OFF'); return; }
    if ((el = t.closest('#sm-play'))) { take(); post('musicPlayPause', S && S.musicPlaying ? 'pause' : 'play'); return; }
    if ((el = t.closest('#sm-prev'))) { take(); post('musicPrev', ''); return; }
    if ((el = t.closest('#sm-next'))) { take(); post('musicNext', ''); return; }
    if ((el = t.closest('#sm-lib')) || (el = t.closest('#sm-title-wrap'))) {
      take();
      try { if (NB && NB.music) NB.music(); } catch (e) { console.warn('music', e); }
      return;
    }
    if ((el = t.closest('#sm-progress'))) {
      take();
      var rect = el.getBoundingClientRect();
      post('musicSeek', String(rect.width > 0 ? clamp((ev.clientX - rect.left) / rect.width, 0, 1) : 0));
      return;
    }
    if ((el = t.closest('#power-btn')) || (el = t.closest('#w-power'))) { take(); post('power', S.bypass ? 'on' : 'off'); return; }
    if ((el = t.closest('#smart-btn')) || (el = t.closest('#w-smart'))) { take(); post('smart', S.smart ? 'off' : 'on'); return; }
    if ((el = t.closest('#preset-btn'))) { take(); post('presetCycle', ''); return; }
    if ((el = t.closest('#ab-btn'))) { take(); post('bypass', S.bypass ? 'off' : 'on'); return; }
    if ((el = t.closest('.mode-btn')) || (el = t.closest('.w-mode-btn'))) { take(); post('mode', el.dataset.mode || ''); return; }
    if ((el = t.closest('.mode-card'))) { take(); post('mode', el.dataset.code || ''); return; }
    if ((el = t.closest('.preset-card'))) {
      if (el.dataset.custom === '1') post('presetById', el.dataset.id || '');
      else post('preset', el.dataset.name || '');
      take();
      return;
    }
    if ((el = t.closest('#sonic-new-preset'))) { take(); post('savePreset', ''); return; }
    if ((el = t.closest('[data-sonic-tone]'))) {
      take();
      kind = el.dataset.sonicTone;
      if (kind === 'bass') { var nb = Math.round((S.quickBass || 0) / 2) * 2 + 2; if (nb > 12) nb = 0; post('bass', String(nb)); }
      else if (kind === 'clarity') post('clarity', String(((Math.round((S.quickClarity || 0) * 10) + 1) % 11) / 10));
      else post('space', String(((Math.round((S.quickSpace || 0) * 10) + 1) % 11) / 10));
      return;
    }
    if ((el = t.closest('[data-sonic-eq]'))) { take(); post('eqBand', el.dataset.sonicEq + ':1'); return; }
    if ((el = t.closest('.dsp-toggle'))) {
      kind = el.dataset.sonicDsp;
      if (kind) { take(); post('dsp', kind + ':' + (dspOn(kind) ? 'off' : 'on')); }
      return;
    }
    if ((el = t.closest('.vis-btn'))) { take(); post('visual', VISUAL_KEYS[el.dataset.style] || 'sonic_core'); return; }
    if ((el = t.closest('.lang-btn'))) { take(); post('lang', el.dataset.lang || 'fr'); return; }
    if ((el = t.closest('.theme-btn'))) { take(); post('theme', el.dataset.theme || 'dark'); return; }
    if ((el = t.closest('.color-btn'))) { take(); post('color', NAME_TO_ACCENT[el.dataset.name] || 'azure'); return; }
    if ((el = t.closest('.eng-toggle'))) {
      take();
      i = qsa('.eng-toggle').indexOf(el);
      if (i === 0) post('rhythm', String(!S.rhythmSync));
      else post('bt', String(!S.btDetect));
      return;
    }
  }, true);

  // Range sliders injected in the output panels (volume, target, intensity, transition).
  // React on 'input' (live drag) and 'change' (release / keyboard / a11y) so the engine follows
  // the thumb in real time; identical state pushes are already ignored by applyState.
  function onOutputSlider(ev) {
    var el = ev.target;
    if (!el || !el.dataset) return;
    var k = el.dataset.sonicSlider;
    if (!k) return;
    if (k === 'volume') post('volume', el.value);
    else if (k === 'target') post('normTarget', el.value);
    else if (k === 'intensity') post('normIntensity', String((+el.value || 0) / 100));
    else if (k === 'transition') post('normTransition', el.value);
  }
  document.addEventListener('input', onOutputSlider, true);
  document.addEventListener('change', onOutputSlider, true);

  // ------------------------------------------------------------------ audio-reactive canvases (real measurements)
  function setupCanvases() {
    if (typeof CanvasRenderingContext2D === 'undefined') return null;
    // Neutralise any drawing call on a detached canvas (the pages' original synthetic loops).
    ['clearRect', 'beginPath', 'moveTo', 'lineTo', 'arc', 'closePath', 'stroke', 'fill', 'fillRect', 'save', 'restore', 'rect', 'ellipse', 'quadraticCurveTo', 'bezierCurveTo', 'strokeRect'].forEach(function (m) {
      var orig = CanvasRenderingContext2D.prototype[m];
      if (typeof orig !== 'function') return;
      CanvasRenderingContext2D.prototype[m] = function () {
        if (this.canvas && !this.canvas.isConnected) return undefined;
        return orig.apply(this, arguments);
      };
    });
    function fresh(id) {
      var old = $(id);
      if (!old || !old.parentNode) return null;
      var c = old.cloneNode(false);
      old.parentNode.replaceChild(c, old);
      return c;
    }
    var out = {};
    if (page === 'home') {
      out.canvas = fresh('plasmaCanvas');
      if (out.canvas) out.ctx = out.canvas.getContext('2d');
      home = {
        powerBtn: $('power-btn'), powerIcon: $('power-icon'), powerLabel: $('power-label'), status: $('status-text'),
        liveDot: $('live-dot'), modeTitle: $('mode-title'), presetName: $('preset-name'),
        smartState: $('smart-state'), smartIcon: $('smart-icon'), smartBtn: $('smart-btn'), presetBtn: $('preset-btn'),
        headerSub: document.querySelector('header p'), lowEnd: null, harm: null, cols: null
      };
      home.lowEnd = document.querySelector('section .absolute.top-1.left-0 span:last-child');
      home.harm = document.querySelector('section .absolute.top-1.right-0 span:last-child');
      var grid = document.querySelector('.grid.grid-cols-3.gap-gutter-sm');
      if (grid) home.cols = Array.prototype.slice.call(grid.children).slice(0, 3);
    } else if (page === 'modes') {
      out.canvas = fresh('miniWave');
      if (out.canvas) out.ctx = out.canvas.getContext('2d');
    } else if (page === 'visualizer') {
      out.canvas = fresh('visCanvas');
      if (out.canvas) out.ctx = out.canvas.getContext('2d');
      out.fpsEl = null;
      qsa('span').some(function (sp) { if (/FPS/i.test(sp.textContent || '')) { out.fpsEl = sp; return true; } return false; });
    } else if (page === 'widget') {
      out.canvas = fresh('wCanvas');
      if (out.canvas) out.ctx = out.canvas.getContext('2d');
    } else {
      return null;
    }
    return out;
  }

  var vis = setupCanvases();

  // v0.7.2 output controls: quick volume + loudness strip on Home, full panel on Settings.
  var outEls = null;
  function setupOutputControls() {
    if (page !== 'home' && page !== 'settings') return;
    var main = document.querySelector('main');
    if (!main) return;
    var box = document.createElement('section');
    box.id = 'sonic-output-panel';
    box.className = 'sober-panel rounded-xl border p-gutter-md flex flex-col gap-gutter-sm';
    var html = '<div class="flex items-center justify-between gap-gutter-xs">' +
      '<span class="font-mono text-label-sm muted-text uppercase tracking-wider">VOLUME LOGICIEL</span>' +
      '<span id="sonic-vol-val" class="font-mono text-mono-sm accent-text">100 %</span></div>' +
      '<div class="flex items-center gap-gutter-xs">' +
      '<button type="button" data-sonic-act="volDown" aria-label="Volume moins" class="w-9 h-9 rounded-md sober-panel border font-mono text-mono-sm cursor-pointer">−</button>' +
      '<input id="sonic-vol-range" data-sonic-slider="volume" type="range" min="0" max="150" step="5" value="100" class="flex-1">' +
      '<button type="button" data-sonic-act="volUp" aria-label="Volume plus" class="w-9 h-9 rounded-md sober-panel border font-mono text-mono-sm cursor-pointer">+</button>' +
      '<button type="button" data-sonic-act="volMute" id="sonic-vol-mute" class="min-h-9 px-gutter-xs rounded-md sober-panel border font-mono text-label-sm cursor-pointer">MUTE</button></div>' +
      '<div id="sonic-vol-warn" class="font-mono text-label-sm accent-rose" style="display:none">Limiteur actif · crêtes protégées</div>' +
      '<div class="flex items-center justify-between gap-gutter-xs">' +
      '<span class="font-mono text-label-sm muted-text uppercase tracking-wider">NORMALISATION</span>' +
      '<span id="sonic-norm-val" class="font-mono text-mono-sm accent-rose">OFF</span></div>' +
      '<div class="flex items-center gap-gutter-xs">' +
      '<button type="button" data-sonic-act="normPrev" aria-label="Mode précédent" class="w-9 h-9 rounded-md sober-panel border font-mono text-mono-sm cursor-pointer">‹</button>' +
      '<span id="sonic-norm-state" class="flex-1 text-center font-mono text-label-sm">OFF</span>' +
      '<button type="button" data-sonic-act="normNext" aria-label="Mode suivant" class="w-9 h-9 rounded-md sober-panel border font-mono text-mono-sm cursor-pointer">›</button></div>';
    if (page === 'settings') {
      html += '<div class="grid grid-cols-3 gap-gutter-xs">' +
        '<button type="button" data-sonic-norm="OFF" class="norm-mode-btn min-h-9 rounded-md sober-panel border font-mono text-label-sm cursor-pointer">OFF</button>' +
        '<button type="button" data-sonic-norm="TRACK" class="norm-mode-btn min-h-9 rounded-md sober-panel border font-mono text-label-sm cursor-pointer">TRACK</button>' +
        '<button type="button" data-sonic-norm="SMART" class="norm-mode-btn min-h-9 rounded-md sober-panel border font-mono text-label-sm cursor-pointer">SMART</button></div>' +
        '<div class="flex items-center justify-between"><span class="font-mono text-label-sm muted-text uppercase">Cible LUFS</span><span id="sonic-target-val" class="font-mono text-label-sm">-16 LUFS</span></div>' +
        '<input id="sonic-target-range" data-sonic-slider="target" type="range" min="-24" max="-12" step="1" value="-16" class="w-full">' +
        '<div class="flex items-center justify-between"><span class="font-mono text-label-sm muted-text uppercase">Intensité</span><span id="sonic-intensity-val" class="font-mono text-label-sm">100 %</span></div>' +
        '<input id="sonic-intensity-range" data-sonic-slider="intensity" type="range" min="0" max="100" step="5" value="100" class="w-full">' +
        '<div class="flex items-center justify-between"><span class="font-mono text-label-sm muted-text uppercase">Transition</span><span id="sonic-transition-val" class="font-mono text-label-sm">1000 ms</span></div>' +
        '<input id="sonic-transition-range" data-sonic-slider="transition" type="range" min="100" max="5000" step="100" value="1000" class="w-full">' +
        '<div class="flex items-center justify-between gap-gutter-xs"><span class="font-mono text-label-sm muted-text uppercase">Protection crêtes</span>' +
        '<button type="button" data-sonic-act="peakToggle" id="sonic-peak-btn" class="min-h-8 px-gutter-sm rounded-md sober-panel border font-mono text-label-sm cursor-pointer">ON</button></div>' +
        '<div id="sonic-norm-info" class="font-mono text-label-sm muted-text">Données insuffisantes</div>';
    }
    box.innerHTML = html;
    main.insertBefore(box, main.firstChild);
    outEls = {
      box: box,
      volVal: document.getElementById('sonic-vol-val'), volRange: document.getElementById('sonic-vol-range'),
      volMute: document.getElementById('sonic-vol-mute'), warn: document.getElementById('sonic-vol-warn'),
      normVal: document.getElementById('sonic-norm-val'), normState: document.getElementById('sonic-norm-state'),
      targetVal: document.getElementById('sonic-target-val'), targetRange: document.getElementById('sonic-target-range'),
      intensityVal: document.getElementById('sonic-intensity-val'), intensityRange: document.getElementById('sonic-intensity-range'),
      transitionVal: document.getElementById('sonic-transition-val'), transitionRange: document.getElementById('sonic-transition-range'),
      peakBtn: document.getElementById('sonic-peak-btn'), normInfo: document.getElementById('sonic-norm-info')
    };
  }
  setupOutputControls();

  function renderOutputControls(s) {
    if (!outEls) return;
    if (outEls.volVal) outEls.volVal.textContent = s.volumeMuted ? 'MUTE' : (Math.round(s.volumePercent) + ' % · ' + fmtDb(s.volumeGainDb));
    if (outEls.volRange) outEls.volRange.value = String(Math.round(s.volumePercent));
    if (outEls.volMute) outEls.volMute.textContent = s.volumeMuted ? 'UNMUTE' : 'MUTE';
    if (outEls.warn) outEls.warn.style.display = (s.volumeClipping || s.bypassThroughLimiter) ? 'block' : 'none';
    var modes = { OFF: 'Désactivée', TRACK: 'Par morceau', SMART: 'Adaptative' };
    var mlabel = s.normMode + ' · ' + (modes[s.normMode] || '');
    if (outEls.normVal) outEls.normVal.textContent = s.normEnabled ? (s.normMode + ' ' + fmtDb(s.normGainDb)) : 'OFF';
    if (outEls.normState) outEls.normState.textContent = mlabel;
    qsa('[data-sonic-norm]').forEach(function (b) {
      var active = b.dataset.sonicNorm === s.normMode;
      b.className = 'norm-mode-btn min-h-9 rounded-md border font-mono text-label-sm cursor-pointer ' + (active ? 'sober-pill-active' : 'sober-panel');
    });
    if (outEls.targetVal) outEls.targetVal.textContent = Math.round(s.normTargetLufs) + ' LUFS';
    if (outEls.targetRange) outEls.targetRange.value = String(Math.round(s.normTargetLufs));
    if (outEls.intensityVal) outEls.intensityVal.textContent = Math.round((s.normIntensity || 0) * 100) + ' %';
    if (outEls.intensityRange) outEls.intensityRange.value = String(Math.round((s.normIntensity || 0) * 100));
    if (outEls.transitionVal) outEls.transitionVal.textContent = Math.round(s.normTransitionMs) + ' ms';
    if (outEls.transitionRange) outEls.transitionRange.value = String(Math.round(s.normTransitionMs));
    if (outEls.peakBtn) outEls.peakBtn.textContent = s.normPeakProtection ? 'ON' : 'OFF';
    if (outEls.normInfo) {
      var parts = [];
      if (isFinite(s.normMeasuredLufs)) parts.push('Mesuré ' + (+s.normMeasuredLufs).toFixed(1) + ' LUFS');
      if (+s.normMeasuredPeakDb > -100) parts.push('Crête ' + (+s.normMeasuredPeakDb).toFixed(1) + ' dBFS');
      if (s.normSource) parts.push('Source: ' + s.normSource);
      outEls.normInfo.textContent = parts.length ? parts.join(' · ') : 'Analyse en cours (2 s de flux)';
    }
  }

  function bands() {
    var sp = A.spectrum || [];
    function avg(a, b) {
      var s = 0, c = 0;
      for (var i = a; i < b && i < sp.length; i++) { s += +sp[i] || 0; c++; }
      return c ? s / c : 0;
    }
    return { bass: clamp(avg(0, 8), 0, 1), mid: clamp(avg(14, 30), 0, 1), high: clamp(avg(32, 48), 0, 1) };
  }
  function audioEnv() {
    var b = bands();
    var rms = clamp(A.rms || 0, 0, 2);
    var peak = clamp(A.peak || 0, 0, 2);
    var energy = clamp(rms * 4.5 + peak * 0.35 + (b.bass + b.mid + b.high) * 0.25, 0, 1.6);
    var beat = (S && S.rhythmSync) ? clamp(A.beat || 0, 0, 1) : 0;
    return { b: b, energy: energy, beat: beat, sp: A.spectrum || [] };
  }

  var T = 0, lastNow = 0, fpsFrames = 0, fpsLast = 0, fpsValue = 0;

  function drawHome(ctx, c, env) {
    var w = c.width, h = c.height, cx = w / 2, cy = h / 2;
    ctx.clearRect(0, 0, w, h);
    var on = !!(S && S.playing);
    var pal = palette();
    var colors = [pal.p, pal.s, pal.p, pal.s, pal.p];
    var energy = on ? clamp(env.energy, 0, 1) : 0;
    var beat = on ? env.beat : 0;
    var phase = on ? T : 0;
    var defs = [
      { baseR: 112, lobes: 5, amp: 16, speed: 1.4, lw: 2.2 }, { baseR: 98, lobes: 7, amp: 14, speed: -1.8, lw: 2.0 },
      { baseR: 84, lobes: 4, amp: 12, speed: 2.2, lw: 1.8 }, { baseR: 70, lobes: 6, amp: 10, speed: -2.5, lw: 1.6 },
      { baseR: 58, lobes: 8, amp: 8, speed: 3.1, lw: 1.4 }
    ];
    defs.forEach(function (L, idx) {
      var bandVal = idx < 2 ? env.b.bass : (idx < 4 ? env.b.mid : env.b.high);
      var ampScale = on ? (0.35 + 0.85 * energy + 0.9 * bandVal + 0.9 * beat) : 0.1;
      ctx.save();
      ctx.beginPath();
      var steps = lowQuality ? 72 : 120;
      for (var i = 0; i <= steps; i++) {
        var ang = (i / steps) * Math.PI * 2;
        var wave = on
          ? Math.sin(ang * L.lobes + phase * L.speed * (0.45 + energy * 1.3)) * (L.amp * ampScale) + Math.cos(ang * (L.lobes - 2) - phase * L.speed * 0.35) * (4 + 9 * bandVal)
          : 0;
        var r = L.baseR * (on ? (0.9 + 0.09 * energy + 0.06 * beat) : 0.94) + wave + (on ? beat * 8 : 0);
        var x = cx + Math.cos(ang) * r, y = cy + Math.sin(ang) * r;
        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.closePath();
      if (on) {
        ctx.fillStyle = idx % 2 === 0 ? pal.g : pal.soft;
        ctx.fill();
        // Soft halo drawn with a wider translucent stroke: shadowBlur is very slow in the Android WebView.
        var savedAlpha = 0.88 - idx * 0.08;
        ctx.strokeStyle = colors[idx];
        ctx.globalAlpha = savedAlpha * (0.16 + 0.10 * energy);
        ctx.lineWidth = L.lw + 5;
        ctx.stroke();
        ctx.globalAlpha = savedAlpha;
        ctx.lineWidth = L.lw;
        ctx.stroke();
      } else {
        ctx.strokeStyle = '#3E384F';
        ctx.globalAlpha = 0.3;
        ctx.lineWidth = L.lw;
        ctx.stroke();
      }
      ctx.restore();
    });
    if (on) {
      for (var s = 0; s < 12; s++) {
        var a2 = (s / 12) * Math.PI * 2 + phase * (0.35 + 0.5 * energy);
        var dist = 122 + Math.sin(phase * 2 + s) * 10 + beat * 12 + energy * 8;
        ctx.fillStyle = s % 2 === 0 ? pal.s : pal.p;
        ctx.beginPath();
        ctx.arc(cx + Math.cos(a2) * dist, cy + Math.sin(a2) * dist, 2 + beat * 1.5 + energy, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  }

  function drawMini(ctx, c, env) {
    var w = c.width, h = c.height, cx = w / 2, cy = h / 2;
    ctx.clearRect(0, 0, w, h);
    var on = !!(S && S.playing);
    var pal = palette();
    var energy = on ? clamp(env.energy, 0, 1) : 0;
    var beat = on ? env.beat : 0;
    var phase = on ? T : 0;
    [32, 22].forEach(function (baseR, idx) {
      ctx.beginPath();
      for (var i = 0; i <= 64; i++) {
        var a = (i / 64) * Math.PI * 2;
        var r = baseR * (on ? 0.94 + 0.08 * energy + 0.05 * beat : 0.94) + Math.sin(a * (idx === 0 ? 5 : 4) + phase * (idx === 0 ? 2 : -2.4) * (0.4 + energy)) * (2 + 6 * energy + 5 * beat);
        var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.closePath();
      ctx.strokeStyle = on ? (idx === 0 ? pal.p : pal.s) : '#3E384F';
      ctx.lineWidth = 1.6;
      ctx.stroke();
    });
  }

  function drawWidget(ctx, c, env) {
    var w = c.width, h = c.height, cx = w / 2, cy = h / 2;
    ctx.clearRect(0, 0, w, h);
    var on = !!(S && S.playing);
    var pal = palette();
    var energy = on ? clamp(env.energy, 0, 1) : 0;
    var beat = on ? env.beat : 0;
    var phase = on ? T : 0;
    [24, 17, 11].forEach(function (baseR, idx) {
      ctx.beginPath();
      for (var i = 0; i <= 56; i++) {
        var a = (i / 56) * Math.PI * 2;
        var wave = on ? Math.sin(a * (5 + idx) + phase * (idx % 2 === 0 ? 1.8 : -2.2) * (0.4 + energy)) * (2 + 4.5 * energy + 4 * beat) : 0;
        var r = baseR * (on ? 0.94 + 0.07 * energy + 0.04 * beat : 0.95) + wave;
        var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
        if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.closePath();
      ctx.strokeStyle = on ? (idx % 2 === 0 ? pal.p : pal.s) : '#4B5563';
      ctx.lineWidth = 1.6;
      ctx.stroke();
    });
  }

  function drawVisualizer(ctx, c, env) {
    var w = c.width, h = c.height, cx = w / 2, cy = h / 2;
    ctx.clearRect(0, 0, w, h);
    var pal = palette();
    var on = !!(S && S.playing);
    var energy = on ? clamp(env.energy, 0, 1) : 0;
    var beat = on ? env.beat : 0;
    var phase = on ? T : 0;
    var style = styleOfVisual(S && S.visual);
    var sp = env.sp;
    ctx.globalAlpha = 1;
    if (style === 'plasma') {
      [116, 98, 80, 62, 46].forEach(function (baseR, idx) {
        var total = 0, cnt = 0;
        var lo = idx * 9, hi = lo + 9;
        for (var k = lo; k < hi && k < sp.length; k++) { total += +sp[k] || 0; cnt++; }
        var bandVal = clamp(cnt ? total / cnt : 0, 0, 1);
        ctx.beginPath();
        for (var i = 0; i <= 100; i++) {
          var a = (i / 100) * Math.PI * 2;
          var r = baseR * (on ? 0.9 + 0.08 * energy + 0.05 * beat : 0.94) + Math.sin(a * (5 + idx) + phase * (idx % 2 === 0 ? 1.8 : -2.2) * (0.4 + energy)) * (on ? 3 + 22 * bandVal + 12 * beat + 8 * energy : 0);
          var x = cx + Math.cos(a) * r, y = cy + Math.sin(a) * r;
          if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
        }
        ctx.closePath();
        ctx.strokeStyle = on ? (idx % 2 === 0 ? pal.p : pal.s) : '#3E384F';
        ctx.lineWidth = 2;
        ctx.stroke();
      });
    } else if (style === 'bars') {
      for (var i = 0; i < 48; i++) {
        var a = (i / 48) * Math.PI * 2 - Math.PI / 2;
        var v = clamp(+sp[i] || 0, 0, 1);
        var amp = on ? (5 + 78 * v * (0.55 + 0.6 * energy) + 14 * beat) : 4;
        ctx.strokeStyle = i % 3 === 0 ? pal.s : pal.p;
        ctx.lineWidth = 2.6;
        ctx.globalAlpha = on ? 0.95 : 0.4;
        ctx.beginPath();
        ctx.moveTo(cx + Math.cos(a) * 58, cy + Math.sin(a) * 58);
        ctx.lineTo(cx + Math.cos(a) * (58 + amp), cy + Math.sin(a) * (58 + amp));
        ctx.stroke();
      }
      ctx.globalAlpha = 1;
    } else if (style === 'waveform') {
      // Never draw a stale PCM buffer while paused: only live waveform data is plotted.
      var wave = on ? (A.waveform || []) : [];
      var n = wave.length;
      ctx.strokeStyle = on ? pal.p : '#3E384F';
      ctx.lineWidth = 2;
      ctx.globalAlpha = on ? 0.95 : 0.35;
      ctx.beginPath();
      if (n > 1) {
        for (var wi = 0; wi < n; wi++) {
          var wx = 30 + (wi / (n - 1)) * (w - 60);
          var wy = cy + clamp(+wave[wi] || 0, -1, 1) * (h * 0.34) * (on ? 1 : 0.15);
          if (wi === 0) ctx.moveTo(wx, wy); else ctx.lineTo(wx, wy);
        }
      } else {
        ctx.moveTo(30, cy); ctx.lineTo(w - 30, cy);
      }
      ctx.stroke();
      ctx.globalAlpha = 1;
    } else if (style === 'neural') {
      var nodes = 16;
      for (var ni = 0; ni < nodes; ni++) {
        var na = (ni / nodes) * Math.PI * 2 + phase * 0.12;
        var nv = clamp(+sp[ni % 48] || 0, 0, 1);
        var nr = 54 + (ni % 4) * 14 + (on ? nv * 26 + energy * 12 : 0);
        var nx = cx + Math.cos(na) * nr, ny = cy + Math.sin(na) * nr;
        ctx.fillStyle = ni % 2 === 0 ? pal.p : pal.s;
        ctx.globalAlpha = on ? 0.45 + 0.55 * nv : 0.25;
        ctx.beginPath();
        ctx.arc(nx, ny, 2 + (on ? nv * 3 + beat * 2 : 0), 0, Math.PI * 2);
        ctx.fill();
        if (ni > 0 && on) {
          var pa = ((ni - 1) / nodes) * Math.PI * 2 + phase * 0.12;
          var pv = clamp(+sp[(ni - 1) % 48] || 0, 0, 1);
          var pr = 54 + ((ni - 1) % 4) * 14 + nv * 26 + energy * 12;
          ctx.strokeStyle = pal.p;
          ctx.globalAlpha = 0.12 + 0.3 * (nv + pv) * 0.5;
          ctx.lineWidth = 1;
          ctx.beginPath(); ctx.moveTo(cx + Math.cos(pa) * pr, cy + Math.sin(pa) * pr); ctx.lineTo(nx, ny); ctx.stroke();
        }
      }
      ctx.globalAlpha = 1;
    } else if (style === 'rings') {
      var speed = 22 + 46 * energy + 30 * beat;
      for (var i = 0; i < 5; i++) {
        var r = (phase * speed + i * 28) % 135;
        ctx.strokeStyle = i % 2 === 0 ? pal.p : pal.s;
        ctx.globalAlpha = on ? Math.max(0.08, 1 - r / 135) : 0.25;
        ctx.lineWidth = 2 + beat;
        ctx.beginPath();
        ctx.arc(cx, cy, r, 0, Math.PI * 2);
        ctx.stroke();
      }
      ctx.globalAlpha = 1;
    } else {
      for (var i = 0; i < 90; i++) {
        var a = i * 2.39996 + phase * (0.3 + 0.5 * energy);
        var v2 = clamp(+sp[i % 48] || 0, 0, 1);
        var dist = Math.sqrt(i / 90) * (88 + 26 * energy + 18 * beat + 20 * v2);
        ctx.fillStyle = i % 3 === 0 ? pal.s : pal.p;
        ctx.globalAlpha = on ? 0.45 + 0.55 * v2 : 0.3;
        ctx.beginPath();
        ctx.arc(cx + Math.cos(a) * dist, cy + Math.sin(a) * dist, 1.6 + 1.8 * energy + 1.4 * beat + 1.2 * v2, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.globalAlpha = 1;
    }
    if (!on) {
      ctx.globalAlpha = 1;
      ctx.fillStyle = '#9CA3AF';
      ctx.font = '11px monospace';
      ctx.textAlign = 'center';
      ctx.fillText(S && S.playing ? 'FLUX AUDIO RÉEL' : 'EN VEILLE · EN ATTENTE DU FLUX AUDIO', cx, cy);
      ctx.textAlign = 'left';
    }
  }

  var rafId = 0, lastFrameAt = 0, drawCostMs = 0, drawSamples = 0, lowFrames = 0;

  // Animation loop: capped at ~30 FPS while audio plays and ~8 FPS at rest. Stops completely
  // when the app is in background or when a native sheet covers the page (setForeground(false)).
  function frame(nowMs) {
    rafId = 0;
    if (!fg) return;
    var playing = !!(S && S.playing);
    var interval = playing ? 33 : 125;
    if (nowMs - lastFrameAt < interval) {
      rafId = window.requestAnimationFrame(frame);
      return;
    }
    lastFrameAt = nowMs;
    if (!lastNow) lastNow = nowMs;
    var dt = Math.min(0.1, Math.max(0, (nowMs - lastNow) / 1000));
    lastNow = nowMs;
    T += dt;
    if (S && vis && vis.ctx) {
      var env = audioEnv();
      var t0 = (window.performance && window.performance.now) ? window.performance.now() : nowMs;
      try {
        if (page === 'home') drawHome(vis.ctx, vis.canvas, env);
        else if (page === 'modes') drawMini(vis.ctx, vis.canvas, env);
        else if (page === 'widget') drawWidget(vis.ctx, vis.canvas, env);
        else if (page === 'visualizer') drawVisualizer(vis.ctx, vis.canvas, env);
      } catch (e) { /* keep the loop alive */ }
      var t1 = (window.performance && window.performance.now) ? window.performance.now() : nowMs;
      drawCostMs = drawCostMs * 0.9 + (t1 - t0) * 0.1;
      drawSamples++;
      if (drawSamples > 10) {
        if (!lowQuality && drawCostMs > 8) { lowQuality = true; lowFrames = 0; }
        else if (lowQuality) {
          if (drawCostMs < 3.5) lowFrames++; else lowFrames = 0;
          if (lowFrames > 150) lowQuality = false;
        }
      }
    }
    fpsFrames++;
    if (nowMs - fpsLast >= 1000) {
      fpsValue = Math.round(fpsFrames * 1000 / Math.max(1, nowMs - fpsLast));
      fpsFrames = 0;
      fpsLast = nowMs;
      if (page === 'visualizer' && vis && vis.fpsEl) vis.fpsEl.textContent = fpsValue + ' FPS';
    }
    rafId = window.requestAnimationFrame(frame);
  }
  if (fg) rafId = window.requestAnimationFrame(frame);

  // "+ NEW PRESET" is a plain span in the original page: make it a real control.
  if (page === 'presets') {
    var sec = findSection('CUSTOM SAVED');
    if (sec) {
      var spans = qsa('span', sec);
      for (var i = 0; i < spans.length; i++) {
        if ((spans[i].textContent || '').trim() === '+ NEW PRESET') {
          spans[i].id = 'sonic-new-preset';
          spans[i].style.cursor = 'pointer';
          spans[i].title = 'Enregistre l\'état actuel comme nouveau profil';
          break;
        }
      }
    }
  }

  // Long press on the Sonic Sphere logo (blur_circular) opens the native tools sheet.
  // Done in JS so that the Settings back arrow, located in the same corner, keeps working.
  (function bindLogoLongPress() {
    var spans = qsa('.material-symbols-outlined');
    var logo = null;
    for (var i = 0; i < spans.length; i++) {
      if ((spans[i].textContent || '').trim() === 'blur_circular') { logo = spans[i].parentElement || spans[i]; break; }
    }
    if (!logo) return;
    var timer = null;
    function clear() { if (timer) { clearTimeout(timer); timer = null; } }
    function fire() {
      timer = null;
      try { if (NB && NB.tools) NB.tools(); } catch (e) { console.warn('tools', e); }
    }
    logo.addEventListener('touchstart', function () { clear(); timer = setTimeout(fire, 600); }, { passive: true });
    logo.addEventListener('touchmove', clear, { passive: true });
    logo.addEventListener('touchend', clear, { passive: true });
    logo.addEventListener('touchcancel', clear, { passive: true });
    logo.addEventListener('contextmenu', function (ev) { ev.preventDefault(); });
    logo.addEventListener('mousedown', function () { clear(); timer = setTimeout(fire, 600); });
    logo.addEventListener('mouseup', clear);
    logo.addEventListener('mouseleave', clear);
  })();

  if (NB && NB.ready) { try { NB.ready(page); } catch (e) {} }
})();
