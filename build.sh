#!/usr/bin/env bash
set -euo pipefail

GRADLE_VERSION="8.9"
if command -v gradle >/dev/null 2>&1; then
  GRADLE="gradle"
else
  CACHE_DIR="${HOME}/.cache/ua-timer-gradle"
  DIST="${CACHE_DIR}/gradle-${GRADLE_VERSION}"
  if [[ ! -x "${DIST}/bin/gradle" ]]; then
    mkdir -p "${CACHE_DIR}"
    TMP_ZIP="${CACHE_DIR}/gradle.zip"
    echo "Downloading Gradle ${GRADLE_VERSION}..."
    curl --fail --location --retry 3 "https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip" -o "${TMP_ZIP}"
    unzip -q -o "${TMP_ZIP}" -d "${CACHE_DIR}"
    rm -f "${TMP_ZIP}"
  fi
  GRADLE="${DIST}/bin/gradle"
fi

"${GRADLE}" --no-daemon assembleDebug
printf '\nAPK: app/build/outputs/apk/debug/app-debug.apk\n'
