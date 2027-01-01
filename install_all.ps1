$ErrorActionPreference = "Continue"
$root = $PSScriptRoot

Write-Host "=== Instalacja pakietu Cat S22 Flip ==="
adb install -r "$root\APK\CoverNotifier-v4.6.apk"
adb install -r "$root\APK\CatProCam-v1.0.apk"
adb install -r "$root\APK\CatFiles-v1.0.apk"
adb install -r "$root\APK\NY97Launcher-v1.0.apk"

Write-Host "=== Nadawanie uprawnien ==="
@'
pm grant com.cats22.covernotifier android.permission.CAMERA 2>&1
pm grant com.cats22.covernotifier android.permission.RECORD_AUDIO 2>&1
pm grant com.cats22.covernotifier android.permission.ACTIVITY_RECOGNITION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_FINE_LOCATION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_COARSE_LOCATION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_BACKGROUND_LOCATION 2>&1
cmd appops set com.cats22.covernotifier SYSTEM_ALERT_WINDOW allow 2>&1
cmd appops set com.cats22.covernotifier FINE_LOCATION allow 2>&1
cmd appops set com.cats22.covernotifier COARSE_LOCATION allow 2>&1

UID_CN=$(dumpsys package com.cats22.covernotifier | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/')
if [ -n "$UID_CN" ]; then
  cmd netpolicy add restrict-background-whitelist $UID_CN 2>&1
fi

pm grant com.cats22.procam android.permission.CAMERA 2>&1
pm grant com.cats22.ny97launcher android.permission.CAMERA 2>&1
pm grant com.cats22.files android.permission.READ_EXTERNAL_STORAGE 2>&1
pm grant com.cats22.files android.permission.WRITE_EXTERNAL_STORAGE 2>&1
cmd appops set com.cats22.files MANAGE_EXTERNAL_STORAGE allow 2>&1
'@ | adb shell

$localMap = "$root\cat-s22-cover-notifier\tools\moja_okolica.c22map"
if (Test-Path $localMap) {
    Write-Host "=== Wgrywanie mapy offline moja_okolica.c22map ==="
    adb push $localMap "/sdcard/Android/data/com.cats22.covernotifier/files/maps/moja_okolica.c22map"
}

Write-Host "GOTOWE! (Po resecie fabrycznym wlacz tez w Ustawieniach: Dostep do powiadomien + Ulatwienia dostepu dla Cover Notifier.)"
