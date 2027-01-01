$ErrorActionPreference = "Continue"
$root = $PSScriptRoot

Write-Host "=== Installing Cat S22 Front-Screen Menu v4.7.3 ==="
adb install -r "$root\APK\CatS22FrontScreenMenu-v4.7.3.apk"

Write-Host "=== Granting runtime permissions ==="
@'
pm grant com.cats22.covernotifier android.permission.CAMERA 2>&1
pm grant com.cats22.covernotifier android.permission.RECORD_AUDIO 2>&1
pm grant com.cats22.covernotifier android.permission.ACTIVITY_RECOGNITION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_FINE_LOCATION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_COARSE_LOCATION 2>&1
pm grant com.cats22.covernotifier android.permission.ACCESS_BACKGROUND_LOCATION 2>&1
pm grant com.cats22.covernotifier android.permission.READ_PHONE_STATE 2>&1
pm grant com.cats22.covernotifier android.permission.READ_CALL_LOG 2>&1
pm grant com.cats22.covernotifier android.permission.READ_CONTACTS 2>&1
pm grant com.cats22.covernotifier android.permission.ANSWER_PHONE_CALLS 2>&1
cmd appops set com.cats22.covernotifier SYSTEM_ALERT_WINDOW allow 2>&1
cmd appops set com.cats22.covernotifier FINE_LOCATION allow 2>&1
cmd appops set com.cats22.covernotifier COARSE_LOCATION allow 2>&1

UID_CN=$(dumpsys package com.cats22.covernotifier | grep -m1 "userId=" | sed 's/.*userId=\([0-9]*\).*/\1/')
if [ -n "$UID_CN" ]; then
  cmd netpolicy add restrict-background-whitelist $UID_CN 2>&1
fi
'@ | adb shell

Write-Host "DONE! Enable Notification Access and Accessibility Service for 'Cat S22 Front-Screen Menu' in Android Settings."
