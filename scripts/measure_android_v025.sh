#!/usr/bin/env bash
# Sonic Sphere v0.25 — outil de mesure pour le test réel Pixel 6a / Android 16.
#
# À exécuter sur un poste où `adb` est installé et où le Pixel 6a est branché (débogage USB activé).
# Ce script ne modifie rien sur le téléphone : il lit l'état du système et écrit un dossier de mesures.
#
# Usage :
#   scripts/measure_android_v025.sh [dossier_sortie] [durée_secondes]
# Exemple (session d'écoute de 15 min, relevé toutes les 5 s) :
#   scripts/measure_android_v025.sh ~/mesures_v025_pixel6a 900
#
# Sorties :
#   <dossier>/device_info.txt        identité de l'appareil, version de l'APK, politiques audio
#   <dossier>/device_metrics.csv     relevé périodique : batterie, température batterie, mémoire, CPU du processus, underruns
#   <dossier>/logcat_audio.txt       journaux AudioTrack / underrun / Sonicsphere / crashs
#   <dossier>/audio_flinger.txt      état du moteur audio Android (fréquence, format, latence si exposée)
#
# Ce que ce script NE fait PAS : il ne mesure ni le rendu acoustique des écouteurs, ni la perception.
# Il fournit les compteurs objectifs (CPU, mémoire, batterie, température, underruns) à croiser avec
# la grille d'écoute de docs/PIXEL6A_VALIDATION_V025.md.

set -u

PKG="com.sonicsphere"
OUT="${1:-android_v025_$(date +%Y%m%d_%H%M%S)}"
DURATION="${2:-0}"

if ! command -v adb >/dev/null 2>&1; then
  echo "adb introuvable. Installez Android Platform Tools puis relancez." >&2
  exit 1
fi

if ! adb get-state >/dev/null 2>&1; then
  echo "Aucun appareil adb connecté. Branchez le Pixel 6a, activez le débogage USB et autorisez l'ordinateur." >&2
  exit 1
fi

mkdir -p "$OUT"
METRICS="$OUT/device_metrics.csv"

{
  echo "== Sonic Sphere v0.25 — mesures appareil =="
  date -u +"date_utc=%Y-%m-%dT%H:%M:%SZ"
  adb shell getprop ro.product.model
  adb shell getprop ro.product.device
  adb shell getprop ro.build.version.release
  adb shell getprop ro.build.version.sdk
  adb shell getprop ro.build.fingerprint
  echo
  echo "== APK installée =="
  adb shell dumpsys package "$PKG" | grep -E "versionName|versionCode|firstInstallTime|lastUpdateTime|codePath" || true
  echo
  echo "== Périphériques de sortie =="
  adb shell dumpsys audio | grep -E "Devices:|A2dp|Wired|USB|sample rate|Sample rate" | head -30 || true
} > "$OUT/device_info.txt" 2>&1

echo "timestamp_utc,battery_level_pct,battery_temp_c,mem_total_pss_kb,cpu_process_pct,underruns_total,audio_flinger_ok" > "$METRICS"

read_battery() { adb shell dumpsys battery | tr -d '\r' | awk -F': ' '/ level:/ {gsub(/ /,"",$2); print $2}'; }
read_temp() { adb shell dumpsys battery | tr -d '\r' | awk -F': ' '/ temperature:/ {gsub(/ /,"",$2); print $2}'; }
read_mem_kb() { adb shell dumpsys meminfo "$PKG" 2>/dev/null | tr -d '\r' | awk '/TOTAL PSS:/ {print $3; exit}'; }
read_cpu() {
  local pid
  pid=$(adb shell pidof "$PKG" 2>/dev/null | tr -d '\r' | awk '{print $1}')
  [ -z "$pid" ] && { echo ""; return; }
  adb shell top -b -n 1 -p "$pid" 2>/dev/null | tr -d '\r' | awk -v p="$pid" '$1 == p {print $9; exit}'
}
read_underruns() {
  adb logcat -d -v brief 2>/dev/null | grep -ciE "underrun|AudioTrack.*(error|underflow)|obtainBuffer timed out" || true
}

trap 'echo; echo "Arrêt demandé."; exit 0' INT TERM

START=$(date +%s)
while true; do
  NOW=$(date +%s)
  ELAPSED=$((NOW - START))
  if [ "$DURATION" -gt 0 ] && [ "$ELAPSED" -ge "$DURATION" ]; then
    break
  fi
  TS=$(date -u +"%Y-%m-%dT%H:%M:%SZ")
  BAT=$(read_battery); TEMP=$(read_temp); MEM=$(read_mem_kb); CPU=$(read_cpu); UND=$(read_underruns)
  FLINGER="1"
  adb shell dumpsys media.audio_flinger >/dev/null 2>&1 || FLINGER="0"
  if [ -n "$TEMP" ]; then TEMP_C=$(awk -v t="$TEMP" 'BEGIN {printf "%.1f", t/10.0}'); else TEMP_C=""; fi
  echo "$TS,${BAT:-},${TEMP_C:-},${MEM:-},${CPU:-},${UND:-},${FLINGER}" >> "$METRICS"
  printf '%s  batté=%s%%  temp=%s°C  PSS=%s kB  CPU=%s%%  underruns=%s\n' "$TS" "${BAT:-?}" "${TEMP_C:-?}" "${MEM:-?}" "${CPU:-?}" "${UND:-?}"
  if [ "$DURATION" -eq 0 ]; then
    break
  fi
  sleep 5
done

adb logcat -d -v time 2>/dev/null | grep -iE "AudioTrack|underrun|SonicSphere|AndroidRuntime|FATAL EXCEPTION|audio_flinger|AudioFlinger" > "$OUT/logcat_audio.txt" 2>&1 || true
adb shell dumpsys media.audio_flinger > "$OUT/audio_flinger.txt" 2>&1 || true

echo
echo "Mesures écrites dans : $OUT"
echo "  - device_info.txt, device_metrics.csv, logcat_audio.txt, audio_flinger.txt"
echo "Rappel : ces compteurs ne remplacent pas la grille d'écoute (docs/PIXEL6A_VALIDATION_V025.md)."
