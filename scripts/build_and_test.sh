#!/usr/bin/env bash
# Enchaîne tests unitaires JVM, lint, APK de debug et APK de release
# (signé si les variables RELEASE_KEYSTORE_* ou keystore.properties sont fournies,
#  sinon non signé : voir docs/BUILD_AND_INSTALL.md § Signature).
set -euo pipefail

cd "$(dirname "$0")/.."

# Valeurs par défaut pratiques pour l'environnement de développement ; surchargeables.
if [[ -z "${JAVA_HOME:-}" && -d "$HOME/tools/jdk17" ]]; then export JAVA_HOME="$HOME/tools/jdk17"; fi
if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/tools/android-sdk" ]]; then export ANDROID_HOME="$HOME/tools/android-sdk"; fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
if [[ -n "${ANDROID_HOME:-}" ]]; then export ANDROID_SDK_ROOT="$ANDROID_HOME"; fi

echo "JAVA_HOME=${JAVA_HOME:-<non défini>}"
echo "ANDROID_HOME=${ANDROID_HOME:-<non défini>}"

set +e
./gradlew testDebugUnitTest --console=plain
TEST_STATUS=$?
./gradlew lintDebug --console=plain
LINT_STATUS=$?
./gradlew assembleDebug --console=plain
BUILD_STATUS=$?
./gradlew assembleRelease --console=plain
RELEASE_STATUS=$?
set -e

echo "------------------------------------------------------------"
echo "testDebugUnitTest : exit $TEST_STATUS"
echo "lintDebug         : exit $LINT_STATUS"
echo "assembleDebug     : exit $BUILD_STATUS"
echo "assembleRelease   : exit $RELEASE_STATUS"

APK="app/build/outputs/apk/debug/app-debug.apk"
if [[ -f "$APK" ]]; then
  echo "APK debug : $APK ($(du -h "$APK" | cut -f1))"
  sha256sum "$APK" || true
else
  echo "APK debug : non généré"
fi

for REL in app/build/outputs/apk/release/app-release.apk app/build/outputs/apk/release/app-release-unsigned.apk; do
  if [[ -f "$REL" ]]; then
    echo "APK release : $REL ($(du -h "$REL" | cut -f1))"
    sha256sum "$REL" || true
  fi
done

if [[ $TEST_STATUS -ne 0 || $BUILD_STATUS -ne 0 || $RELEASE_STATUS -ne 0 ]]; then exit 1; fi
exit 0
