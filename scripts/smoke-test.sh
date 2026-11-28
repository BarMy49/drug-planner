#!/bin/sh
# Instaluje APK, uruchamia aplikację i sprawdza, że nie padła (używane dla wersji release po R8).
set -e
apk="$1"
adb install -r "$apk"
adb logcat -c
adb shell am start -W -n pl.drugplanner/.MainActivity
sleep 15
if adb logcat -d -b crash | grep -q "pl.drugplanner"; then
  adb logcat -d -b crash
  echo "Aplikacja uległa awarii po uruchomieniu"
  exit 1
fi
adb shell pidof pl.drugplanner > /dev/null || { echo "Proces aplikacji nie działa"; exit 1; }
echo "OK: aplikacja działa"
