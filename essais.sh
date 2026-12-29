#!/bin/sh
# Les essais d'igor-android, là où la CI les fait : ./essais.sh [rapide|complet|apk]
# Aucun secret n'est requis : sans MAPBOX_DOWNLOADS_TOKEN, le module :explorer est exclu.
set -e

cd "$(dirname "$0")"

case "${1:-complet}" in
  rapide)
    echo "== Essai rapide : compilation seule du téléphone (avant chaque commit) =="
    ./gradlew --console=plain :telephone:compileDebugKotlin
    ;;
  complet)
    echo "== Essais complets : les tâches « Essais » de la CI, puis ses APK de débogage =="
    ./gradlew --console=plain :commun:test :theme-ecrans:testDebugUnitTest :voiture:test :voiture-android:testDebugUnitTest :voiture-ecrans:testDebugUnitTest :explorer-ecrans:testDebugUnitTest :telephone:testDebugUnitTest :liaison:testDebugUnitTest :connect-contrat:test :connect-fit:test :connect-garmin:test :connect:testDebugUnitTest
    # Une bibliothèque peut passer tous les essais et refuser d'entrer dans l'APK.
    ./gradlew --console=plain :telephone:assembleDebug :liaison:assembleDebug :connect:assembleDebug
    ;;
  apk)
    echo "== Construction des APK de débogage des trois applications =="
    ./gradlew --console=plain :telephone:assembleDebug :liaison:assembleDebug :connect:assembleDebug
    ;;
  *)
    echo "Usage : ./essais.sh [rapide|complet|apk]"
    echo "  rapide  : compilation seule du téléphone, avant chaque commit"
    echo "  complet : tous les essais, identiques à la CI (défaut, environ 10 minutes)"
    echo "  apk     : APK de débogage de Igor, Igor Liaison et Igor Connect"
    exit 2
    ;;
esac
