#!/usr/bin/env bash
# Installe l'APK dans l'émulateur et prend des captures des écrans principaux.
set -x
PKG=com.gaspard.pokescan
APK=$(ls apk/*.apk | head -1)
mkdir -p shots

adb install -r -g "$APK"

start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity "$@"; }
shot() { sleep "$2"; adb exec-out screencap -p > "shots/$1.png"; }

# 1. Écran scanner (caméra de l'émulateur)
start
shot 01_scanner 8

# 2. Fiche d'une carte avec ses prix Cardmarket
start --es cardId swsh3-136
shot 02_fiche_carte 15

# 3. Fiche descendue (état, quantité, prix, bouton de vente)
adb shell input swipe 540 1800 540 600 400
shot 03_fiche_vente 3

# 4. Liste « À vendre » avec des cartes d'exemple
start --ez seed true --es tab ventes
shot 04_a_vendre 20

# 5. Recherche manuelle
start
sleep 6
adb shell input tap 990 230
sleep 2
adb shell input text "Pikachu"
adb shell input keyevent 66
shot 05_recherche 12

# 6. Fiche en anglais (langue changée)
start --es lang en --es cardId swsh3-136
shot 06_fiche_anglais 25

# 7. Menu des langues
start --es lang fr
sleep 6
adb shell input tap 800 230
shot 07_menu_langues 3

# 8. Liste avec cases à cocher + mise en vente en série (Cardmarket dans l'app)
start --ez seed true --es tab ventes
sleep 8
adb shell input tap 150 470
shot 08_selection 3
start --ez sellDemo true
shot 09_mise_en_vente 30

adb logcat -d > shots/logcat.txt
adb logcat -d -s PokeScan > shots/pokescan_log.txt
exit 0
