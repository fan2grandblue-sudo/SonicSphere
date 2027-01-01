# Limites V0.38

## 1. Non vérifié (honnêteté)

- **Aucun morceau original** : Grand Blue OP1 (« Grand Blue » de Shōnan no Kaze), Cyberpunk OST
  (« I Really Want to Stay at Your House »), Black Sorrow ne sont pas dans l'environnement. Toutes les
  mesures sont synthétiques (déterministes, 48 kHz, blocs 256) et ne disent rien du rendu exact de ces titres.
- **Aucun Pixel 6a, Android 16, émulateur** : pas de test AudioTrack réel, Bluetooth, route audio,
  changement d'appel, RSS, ART, chauffe, batterie.
- **Aucune écoute humaine** : « voix derrière les basses », « spatialisation perceptible » ne sont
  approchés que par des métriques ; aucun rendu synthétique ne prouve une immersion perceptible.
- **Décodeurs Android non exécutés** : MediaExtractor/MediaCodec non validés ; seuls JLayer/JAAD JVM le sont.
- **Build APK** : vérifie le paquet, la version, la signature et le SHA-256, pas le son sur appareil.

## 2. Limites techniques V0.38

1. **Voix/basses** : Δ voix +1,162/+1,435/+1,718 dB, Δ basses −0,273/−0,259/−0,236 dB (banc 11 signaux) ;
   V0.37 : +1,176/+1,422/+1,714 et −0,265/−0,283/−0,237. Donc voix CINEMATIC/DREAM +0,013/+0,004 dB,
   DIRECTOR −0,014 ; basses meilleures en CINE/DREAM, −0,008 dB en DIRECTOR. **Pas de supériorité nette
   sur la voix** : comparable à V0.37, ≤ V0.34.
2. **Banc A/B 16 items** : voix hors démarrage 1,976/3,046/3,278 vs V0.37 1,949/3,030/3,264
   (+0,027/+0,016/+0,014, sous tolérance 0,10) ; ≤ V0.34 (2,231/3,065/3,396), mais au-dessus de V0.36
   (1,966/2,853/3,198) en CINEMATIC/DREAM. Raw (avec démarrage) : 2,524/3,524/3,685 vs V0.35
   2,786/3,552/3,758.
3. **Télémétrie ITD voix** : 0 µs assumé ; aucun élargissement vocal par ITD.
4. **DREAMSCAPE** : accents/respiration désactivés (D7) ; errAbs 1,372 dB > V0.37 1,234 et > V0.36 1,266 ;
   dérive mono −6,40 dB vs +1,87 en V0.37 (sous la borne 6,0 du test mais en retrait).
5. **Balance** : erreur A/B en hausse (0,546/0,581/0,670 vs V0.37 0,486/0,521/0,541) ; biais signé
   meilleur (DIR −0,015, CINE +0,037, DREAM +0,055) ; |biais| final 0,439/0,629/0,697 vs 0,426/0,585/0,628.
   Pans durs : wet remplit le canal opposé (~±14,9 dB de sortie) — latéralisation conservée, pas le
   rapport dB d'entrée.
6. **Spatial** : les pauses de respiration baissent `|az|` (0,224/0,382/0,397 vs V0.37 0,240/0,441/0,439)
   et la vitesse CINEMATIC (68,35 vs 70,09 dB/s) ; pan CINEMATIC −0,06 dB. C'est un choix assumé.
   Aucune séparation de sources réelle (simple split 200 Hz).
7. **Protection** : true peak max A/B 0,9802 ; marge ~2 % ; estimation 4× 12 taps, pas une garantie
   universelle. Chaîne complète H : voix steady 1,425 vs 1,353 en V0.37 (tolérance +0,10).
   THD −70,94 dB identique ; **IMD non mesurée séparément**.
8. **Démarrage** : fades 10/30 ms non validés à l'écoute ; test non-clic sur signal stationnaire.
9. **Performance** : V0.38 mesurée 0,615× la V0.37 (20,0× vs 32,6× temps réel JVM en thread CPU ;
   19,9–20,1× en débit), cause non isolée ; tas JVM +0,3 Mo (pas RSS). Aucune garantie Pixel 6a.
10. **Tests** : `V038BassVocalTest` tolère 0,15 dB de réduction basses max (au lieu de 0,10) ;
    `V038AbComparisonTest` tolère +0,10 dB voix vs V0.37 et −0,08 `|az|` ; `V038SmartStartupTest` et
    `V038PreanalysisTest` couvrent le cycle de vie en JVM seulement. Un bug de dénominateur du test
    balance V0.38 a été trouvé et corrigé (D8). Détail : [AUDIT_V038.md](AUDIT_V038.md) §4.
11. **Historique** : les CSV V0.34–V0.37 des bancs V0.38 sont recalculés avec la même chaîne de test ;
    de petits écarts avec les rapports d'époque sont possibles. Les anciens rapports/CSV restent intacts.
12. **Non-régression** : la suite JVM complète et ses totaux sont dans [TEST_REPORT_V038.md](TEST_REPORT_V038.md).
