#!/usr/bin/env python3
"""Analyse des CSV du banc v0.28 (docs/measurements/v028, 48 kHz).

Usage : python3 scripts/analysis_v028.py [dossier]   (defaut : docs/measurements/v028)
Lit ab_summary_v028.csv, ab_modes_v028.csv, ab_intensity_v028.csv, motion_v028.csv,
performance_v028.csv et affiche les chiffres cites dans les documents v0.28.
Aucune dependance externe ; n'ecrit rien.
"""
import csv, sys, os

D = (sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', 'docs', 'measurements', 'v028')).rstrip('/') + '/'
SMART = ['director', 'cinematic', 'dreamscape']
OLD = ['3d', '4d', '8d', '16d', 'atmos_360', 'reverb_room', 'binaural']
CFG = ['original'] + OLD + SMART

def load(name):
    return list(csv.DictReader(open(D + name, encoding='utf-8')))

S = load('ab_summary_v028.csv')
M = load('ab_modes_v028.csv')
I = load('ab_intensity_v028.csv')
T = load('motion_v028.csv')
P = load('performance_v028.csv')

def f(r, c):
    return float(r[c])
def mean(rs, c):
    return sum(f(r, c) for r in rs) / len(rs)
def mn(rs, c):
    return min(f(r, c) for r in rs)
def mx(rs, c):
    return max(f(r, c) for r in rs)
def get(item, cfg):
    return next(r for r in S if r['item'] == item and r['config'] == cfg)
def sel(cfg):
    return [r for r in S if r['config'] == cfg]
ITEMS = list(dict.fromkeys(r['item'] for r in S))
print('colonnes ab_summary :', len(S[0]), '| lignes :', len(S))
print(' | '.join(S[0].keys()))
print('colonnes ab_modes   :', len(M[0]), '| lignes :', len(M))
print('colonnes ab_intensity:', len(I[0]), '| lignes :', len(I))
print('colonnes motion     :', len(T[0]), '| lignes :', len(T))
print('colonnes performance:', len(P[0]), '| lignes :', len(P))

print('\n== 1. MOYENNES PAR CONFIGURATION (20 materiaux) ==')
cols = [('delta_side_pct', 'dside%'), ('out_side_pct', 'side%'), ('delta_width_db', 'dwid'), ('bal_swing_db', 'swing'),
        ('bal_swing_body_db', 'swB'), ('bal_swing_hi_db', 'swH'), ('delta_rms_db', 'dRMS'), ('delta_sub_db', 'dSub'),
        ('delta_low_db', 'dLow'), ('delta_body_db', 'dBody'), ('delta_voice_db', 'dVoice'), ('delta_high_db', 'dHigh'),
        ('out_corr', 'corr'), ('veto_pct', 'veto'), ('active_pct', 'act'), ('neutral_pct', 'neut'),
        ('out_tp_est_dbtp', 'TP'), ('out_peak_dbfs', 'peak'), ('max_sample_jump', 'jump'), ('zero_run_ms', 'zero')]
print('cfg'.ljust(12) + ''.join(n.rjust(8) for _, n in cols))
for c in CFG:
    rs = sel(c)
    print(c.ljust(12) + ''.join(('%.2f' % mean(rs, k)).rjust(8) for k, _ in cols))

print('\n== 2. EXTREMES SMART ==')
for c in SMART:
    rs = sel(c)
    print(c, 'dRMS [%.2f, %.2f]' % (mn(rs, 'delta_rms_db'), mx(rs, 'delta_rms_db')),
          '| dSide [%.2f, %.2f]' % (mn(rs, 'delta_side_pct'), mx(rs, 'delta_side_pct')),
          '| dSub [%.2f, %.2f]' % (mn(rs, 'delta_sub_db'), mx(rs, 'delta_sub_db')),
          '| dLow [%.2f, %.2f]' % (mn(rs, 'delta_low_db'), mx(rs, 'delta_low_db')),
          '| dBody [%.2f, %.2f]' % (mn(rs, 'delta_body_db'), mx(rs, 'delta_body_db')),
          '| dVoice [%.2f, %.2f]' % (mn(rs, 'delta_voice_db'), mx(rs, 'delta_voice_db')),
          '| veto max %.2f' % mx(rs, 'veto_pct'), '| act min %.1f' % mn(rs, 'active_pct'), '| neut max %.2f' % mx(rs, 'neutral_pct'),
          '| TP max %.2f' % mx(rs, 'out_tp_est_dbtp'), '| peak max %.2f' % mx(rs, 'out_peak_dbfs'), '| corr [%.2f, %.2f]' % (mn(rs, 'out_corr'), mx(rs, 'out_corr')),
          '| jump max %.2f' % mx(rs, 'max_sample_jump'), '| zero max %.0f' % mx(rs, 'zero_run_ms'))
    print('   orb req [%.2f, %.2f] -> tel [%.2f, %.2f] | wide req [%.2f, %.2f] -> tel [%.2f, %.2f]' % (
        mn(rs, 'max_orbit_req'), mx(rs, 'max_orbit_req'), mn(rs, 'tel_orbit_max'), mx(rs, 'tel_orbit_max'),
        mn(rs, 'max_wide_req'), mx(rs, 'max_wide_req'), mn(rs, 'tel_wide_max'), mx(rs, 'tel_wide_max')))
    print('   az body req [%.2f, %.2f] -> tel [%.2f, %.2f] | az high req [%.2f, %.2f] -> tel [%.2f, %.2f]' % (
        mn(rs, 'max_az_body_req'), mx(rs, 'max_az_body_req'), mn(rs, 'tel_az_body_max'), mx(rs, 'tel_az_body_max'),
        mn(rs, 'max_az_high_req'), mx(rs, 'max_az_high_req'), mn(rs, 'tel_az_high_max'), mx(rs, 'tel_az_high_max')))
    print('   ITD body mean %.0f [%.0f, %.0f] | ITD high mean %.0f [%.0f, %.0f] | sideBoost tel [%.2f, %.2f] | dryMin [%.2f, %.2f] | bassTrimMean %.2f' % (
        mean(rs, 'tel_itd_absmax_us'), mn(rs, 'tel_itd_absmax_us'), mx(rs, 'tel_itd_absmax_us'),
        mean(rs, 'tel_itd_high_absmax_us'), mn(rs, 'tel_itd_high_absmax_us'), mx(rs, 'tel_itd_high_absmax_us'),
        mn(rs, 'tel_side_boost_max_db'), mx(rs, 'tel_side_boost_max_db'), mn(rs, 'tel_dry_min'), mx(rs, 'tel_dry_min'),
        mean(rs, 'tel_peak_trim_min')))
    print('   elev req [%.2f, %.2f] | reverb req mean %.1f [%.1f, %.1f] | distance req [%.2f, %.2f] | max_bass_req %.3f' % (
        mn(rs, 'max_elev_req'), mx(rs, 'max_elev_req'), mean(rs, 'max_reverb_req'), mn(rs, 'max_reverb_req'), mx(rs, 'max_reverb_req'),
        mn(rs, 'max_distance_req'), mx(rs, 'max_distance_req'), mx(rs, 'max_bass_req')))

print('\n== 3. TABLE PAR MATERIAU (SMART) ==')
hdr = 'item'.ljust(22) + 'cfg'.ljust(10) + 'dSide dWid  swing swB  swH  dRMS  dSub  dLow  dBody dVoice corr  veto act  orbT  azB   azH   itdB itdH  dry  '
print(hdr)
for it in ITEMS:
    for c in SMART:
        r = get(it, c)
        print(it.ljust(22) + c.ljust(10) + ('%5.2f %5.1f %5.1f %5.1f %5.1f %5.2f %5.2f %5.2f %5.2f %5.2f %5.2f %5.1f %5.1f %5.2f %5.2f %5.2f %5.0f %5.0f %5.2f' % (
            f(r, 'delta_side_pct'), f(r, 'delta_width_db'), f(r, 'bal_swing_db'), f(r, 'bal_swing_body_db'), f(r, 'bal_swing_hi_db'),
            f(r, 'delta_rms_db'), f(r, 'delta_sub_db'), f(r, 'delta_low_db'), f(r, 'delta_body_db'), f(r, 'delta_voice_db'),
            f(r, 'out_corr'), f(r, 'veto_pct'), f(r, 'active_pct'), f(r, 'tel_orbit_max'), f(r, 'tel_az_body_max'), f(r, 'tel_az_high_max'),
            f(r, 'tel_itd_absmax_us'), f(r, 'tel_itd_high_absmax_us'), f(r, 'tel_dry_min'))))

print('\n== 4. MATERIAUX : ORIGINAL ==')
for it in ITEMS:
    r = get(it, 'original')
    print(('%-22s kind=%-12s srcRMS=%6.2f srcPeak=%6.2f srcTP=%5.2f side=%5.2f wid=%6.1f swing=%5.1f corr=%.2f zero=%.0f' % (
        it, r['kind'], f(r, 'src_rms_dbfs'), f(r, 'src_peak_dbfs'), f(r, 'src_tp_est_dbtp'), f(r, 'out_side_pct'), f(r, 'out_width_db'),
        f(r, 'bal_swing_db'), f(r, 'out_corr'), f(r, 'zero_run_ms'))))

print('\n== 5. AB_MODES (17 paires x 20) ==')
print('colonnes ab_modes:', list(M[0].keys()))
for (a, b) in [('director', 'cinematic'), ('director', 'dreamscape'), ('cinematic', 'dreamscape')]:
    rs = [r for r in M if r['pairA'] == a and r['pairB'] == b]
    res = [f(r, 'resid_level_matched_db') for r in rs]
    print('%s|%s resid_lm mean %.2f [%.2f, %.2f] <=-5.5: %d/20 | raw %.2f | dside %.2f pt | dswing %.2f | swB A %.2f B %.2f | swH A %.2f B %.2f | frames>1 mean %.2f%% max %.2f%%' % (
        a, b, mean(rs, 'resid_level_matched_db'), min(res), max(res), sum(1 for v in res if v <= -5.5), mean(rs, 'resid_raw_db'),
        mean(rs, 'delta_side_pt'), mean(rs, 'delta_bal_swing_db'), mean(rs, 'A_bal_swing_body_db'), mean(rs, 'B_bal_swing_body_db'),
        mean(rs, 'A_bal_swing_hi_db'), mean(rs, 'B_bal_swing_hi_db'), mean(rs, 'frames_matched_gt1db_pct'), mx(rs, 'frames_matched_gt1db_pct')))
    cl = {k: sum(1 for r in rs if f(r, k) > 0) for k in ['delta_side_pt', 'delta_bal_swing_db', 'delta_bal_swing_hi_db', 'delta_width_db']}
    print('   B>A counts:', cl)
for c in SMART:
    rs = [r for r in M if r['pairA'] == 'original' and r['pairB'] == c]
    print('original|%s raw %.2f lm %.2f dside %.2f dswing %.2f (%s -> %s) frames>1 %.2f%%' % (c, mean(rs, 'resid_raw_db'), mean(rs, 'resid_level_matched_db'),
        mean(rs, 'delta_side_pt'), mean(rs, 'delta_bal_swing_db'), '%.1f' % mean(rs, 'A_bal_swing_db'), '%.1f' % mean(rs, 'B_bal_swing_db'), mean(rs, 'frames_matched_gt1db_pct')))

print('\n== 6. INTENSITE (4 materiaux x 2 anciens modes x 4 intensites x 3 styles) ==')
print('colonnes:', list(I[0].keys()))
best = [r for r in I if r['best_match_for']]
for c in SMART:
    rs = [r for r in best if r['best_match_for'] == c]
    ints = [r['old_intensity'] for r in rs]
    print('%s best: n=%d ints=%s | swing old %.2f smart %.2f ratio %.2f | dRMS old %.2f smart %.2f | side old %.2f smart %.2f | width old %.1f smart %.1f | corr old %.2f smart %.2f | dlow n/a | resid_lm %.2f' % (
        c, len(rs), ints, mean(rs, 'old_bal_swing_db'), mean(rs, 'smart_bal_swing_db'), mean(rs, 'swing_ratio'), mean(rs, 'old_delta_rms_db'), mean(rs, 'smart_delta_rms_db'),
        mean(rs, 'old_side_pct'), mean(rs, 'smart_side_pct'), mean(rs, 'old_width_db'), mean(rs, 'smart_width_db'),
        mean(rs, 'old_corr'), mean(rs, 'smart_corr'), mean(rs, 'resid_level_matched_db')))
print('detail best-match:')
for r in best:
    print('  ', r['item'], r['old_mode'], 'int', r['old_intensity'], '->', r['best_match_for'], '| swing old %.1f smart %.1f ratio %.2f | dRMS %.2f/%.2f | side %.1f/%.1f | width %.1f/%.1f | corr %.2f/%.2f' % (
        f(r, 'old_bal_swing_db'), f(r, 'smart_bal_swing_db'), f(r, 'swing_ratio'), f(r, 'old_delta_rms_db'), f(r, 'smart_delta_rms_db'), f(r, 'old_side_pct'), f(r, 'smart_side_pct'),
        f(r, 'old_width_db'), f(r, 'smart_width_db'), f(r, 'old_corr'), f(r, 'smart_corr')))
print('anciens modes par intensite (moyenne 4 items x 3 styles x 2 modes):')
for inten in ['0.40', '0.60', '0.80', '1.00']:
    rs = [r for r in I if r['old_intensity'] == inten]
    print('  int %s: swing %.1f dRMS %.2f side %.1f width %.1f corr %.2f' % (inten, mean(rs, 'old_bal_swing_db'), mean(rs, 'old_delta_rms_db'), mean(rs, 'old_side_pct'), mean(rs, 'old_width_db'), mean(rs, 'old_corr')))
for mode in ['4d', '8d']:
    rs = [r for r in I if r['old_mode'] == mode]
    print('  %s: swing %.1f dRMS %.2f side %.1f width %.1f corr %.2f' % (mode, mean(rs, 'old_bal_swing_db'), mean(rs, 'old_delta_rms_db'), mean(rs, 'old_side_pct'), mean(rs, 'old_width_db'), mean(rs, 'old_corr')))
for c in SMART:
    rs = [r for r in I if r['smart_style'] == c]
    print('  SMART %s (toutes lignes): swing %.1f dRMS %.2f side %.1f width %.1f corr %.2f' % (c, mean(rs, 'smart_bal_swing_db'), mean(rs, 'smart_delta_rms_db'), mean(rs, 'smart_side_pct'), mean(rs, 'smart_width_db'), mean(rs, 'smart_corr')))

print('\n== 7. MOUVEMENT (motion_v028) ==')
print('colonnes:', list(T[0].keys()))
for c in SMART + ['4d', '8d']:
    spans_b = []; spans_h = []; zc = 0
    for it in ITEMS:
        rs = [r for r in T if r['item'] == it and r['config'] == c]
        if not rs:
            continue
        b = [f(r, 'itd_us') for r in rs]; h = [f(r, 'itd_high_us') for r in rs]
        spans_b.append(max(b) - min(b)); spans_h.append(max(h) - min(h))
        if min(b) < -10 and max(b) > 10:
            zc += 1
    print('%s: ITD body span mean %.0f [%.0f, %.0f] | high span mean %.0f [%.0f, %.0f] | body crosses 0: %d/20' % (
        c, sum(spans_b) / len(spans_b), min(spans_b), max(spans_b), sum(spans_h) / len(spans_h), min(spans_h), max(spans_h), zc))

print('\n== 8. PERFORMANCE ==')
for c in CFG:
    rs = [r for r in P if r['config'] == c]
    if not rs:
        continue
    print('%-12s us/block mean %7.1f [%.1f, %.1f] | realtime min %.1fx mean %.1fx | blocks mean %.0f' % (
        c, mean(rs, 'render_us_per_block'), mn(rs, 'render_us_per_block'), mx(rs, 'render_us_per_block'), mn(rs, 'realtime_x'), mean(rs, 'realtime_x'), mean(rs, 'blocks')))
