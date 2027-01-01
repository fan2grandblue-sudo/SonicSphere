# Notes de version — Sonic Sphere v0.38.0-alpha01 « Autonomous Audit & Audio Integrity »

**Type :** pré-release de test · **Date :** 2027-01-01 · **Base :** V0.37.0-alpha01 (`4e83cdc`)
**Statut :** non validée sur Pixel 6a, Android 16, ni à l'écoute. Aucune release stable.

## Résumé

Audit autonome du moteur V0.37 et correctifs ciblés : télémétrie ITD voix honnête (0 µs), porte
d'équilibre reclassée, métrique d'activité de la garde TP corrigée (seuil 0,05 dB, `touched` conservé),
limiteur basses V0.37 conservé (essais d'enveloppes plus lentes rejetés), gestes ponctuels ACCENT et
pauses de respiration en DIRECTOR/CINEMATIC (DREAMSCAPE désactivé après mesure), cache de préanalyse
corrigé (`m[4]`), `clearScore()` complété, « Hikaru Nara » corrigé (Your Lie in April OP1 ; Grand Blue
OP1 = « Grand Blue » de Shōnan no Kaze), tests V0.38 et graphiques ajoutés, documentation complète.
Aucune dépendance ajoutée, aucun son artificiel, aucune permission.

## Chiffres clés (JVM synthétique, 48 kHz, blocs 256)

- **Voix/basses** (11 signaux, DIR/CINE/DREAM) : voix hors démarrage 1,872/2,322/3,108 dB
  (V0.37 1,892/2,291/3,103 ; ≤ V0.34 2,127/2,614/3,166) ; basses Δ −0,273/−0,259/−0,236 dB
  (V0.37 −0,265/−0,283/−0,237 ; V0.36 −0,175/−0,207/−0,163).
- **Limiteur basses** : actif 14,9/15,3/15,4 % (V0.37 20,5/22,4/22,2).
- **A/B 16 items** : voix hors démarrage 1,976/3,046/3,278 dB (V0.34 2,231/3,065/3,396 ; V0.37
  1,949/3,030/3,264) ; basses −0,128/−0,052/−0,041 (V0.37 −0,130/−0,078/−0,053) ; true peak max 0,9802.
- **Spatial** : gestes 6,19/9,94/7,13 (V0.37 5,38/9,31/7,06) ; pan 7,13/8,22/7,95 dB (V0.37
  6,82/8,28/7,82) ; side 19,84/27,19/28,22 % (V0.37 19,82/27,35/28,24) ; `|az|` 0,224/0,382/0,397
  (V0.37 0,240/0,441/0,439, baisse due aux pauses de respiration).
- **Balance** : biais signé −0,015/+0,037/+0,055 ; |biais| final 0,439/0,629/0,697 (V0.37
  0,426/0,585/0,628) ; gate toujours 1,000.
- **Protection** : THD −70,94 dB (identique V0.37) ; spatial seul 1,2689 / 205 clips → garde TP
  indispensable ; config B 0,9933, Bs 0,9511, H V0.38 0,9752.
- **Démarrage SMART** : premier bloc actif, 0 neutre, fades 10/30 ms, latence 263 éch. = 5,479 ms.
- **Préanalyse JVM** : WAV 39 événements, WAV mono 19, MP3 31, M4A 116 ; cache 44100/2, 48000/1,
  MP3, M4A ; 124/124 ticks en phase ; décodeurs Android non exécutés.
- **Performance JVM** : 20,1/19,9/20,1× temps réel (V0.37 32,9/31,2/33,8× ; rapport 0,615×) ; tas +0,3 Mo. CPU mobile non mesuré.

## Limites principales

Voir [LIMITS_V038.md](LIMITS_V038.md) et [AUDIT_V038.md](AUDIT_V038.md) : pas de morceau original, pas
de Pixel 6a/Android 16/émulateur, pas d'écoute ; DREAM errAbs 1,372 dB ; `|az|`/vitesse CINE en baisse ;
CPU JVM 0,63× V0.37 ; seuils V0.38 ajustés et tracés ; IMD non mesurée séparément.
