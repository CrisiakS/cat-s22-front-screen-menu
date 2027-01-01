# Skrypt przywracajacy ustawienia Cat S22 Flip sprzed optymalizacji baterii
# Uruchom w PowerShell przy podlaczonym telefonie z wlaczonym debugowaniem USB.

$ErrorActionPreference = "Continue"

Write-Host "Sprawdzam polaczenie ADB..." -ForegroundColor Cyan
adb devices

Write-Host "`n1. Przywracanie wylaczonych pakietow systemowych..." -ForegroundColor Cyan
$disabledPackages = @(
    "com.mmax.connectdiagnostics",
    "com.mmax.privacyPolicy",
    "com.xthink.logkit",
    "com.teleepoch.AutoTests",
    "com.google.android.apps.wellbeing",
    "com.google.android.feedback",
    "com.google.android.partnersetup",
    "com.google.android.gms.location.history",
    "com.google.android.printservice.recommendation",
    "com.android.printspooler",
    "com.android.bips",
    "com.android.dreams.basic",
    "com.android.egg",
    "com.android.protips",
    "com.android.bookmarkprovider",
    "com.google.android.safetycore"
)

foreach ($pkg in $disabledPackages) {
    adb shell pm enable --user 0 $pkg
}

Write-Host "`n1b. Przywracanie pakietow Sprint (install-existing) i appops dla T-Mobile/Sprint..." -ForegroundColor Cyan
foreach ($pkg in @("com.sprint.w.installer", "com.sprint.ms.smf.services")) {
    adb shell cmd package install-existing $pkg
}
foreach ($pkg in @("com.tmobile.pr.mytmobile", "com.tmobile.echolocate", "com.tmobile.pr.adapt", "com.sprint.ce.updater")) {
    adb shell cmd appops reset $pkg
    adb shell am set-standby-bucket $pkg active
}

Write-Host "`n2. Przywracanie ustawien global/system/secure..." -ForegroundColor Cyan
adb shell settings put global wifi_scan_always_enabled 1
adb shell settings put global mobile_data_always_on 1
adb shell settings put global network_recommendations_enabled 1
adb shell settings put global network_scoring_ui_enabled 1
adb shell settings put global activity_starts_logging_enabled 1
adb shell settings put global transition_animation_scale 1.0
adb shell settings delete global animator_duration_scale
adb shell settings delete global adaptive_battery_management_enabled
adb shell settings delete global device_idle_constants
adb shell settings put global low_power_trigger_level 0
adb shell settings put global stay_on_while_plugged_in 7
adb shell cmd netpolicy set restrict-background false
adb shell settings delete global private_dns_mode
adb shell settings delete global private_dns_specifier

adb shell settings put system screen_off_timeout 1800000
adb shell settings put system haptic_feedback_enabled 1
adb shell settings put system sound_effects_enabled 1
adb shell settings put system lockscreen_sounds_enabled 1
adb shell settings put system dtmf_tone 1

adb shell settings put secure double_tap_to_wake 1
adb shell settings put secure wake_gesture_enabled 1

Write-Host "`n3. Przywracanie uprawnien w tle (appops i standby-bucket)..." -ForegroundColor Cyan
$restrictedApps = @(
    "pl.zabka.apb2c",
    "pl.mpay.app",
    "pl.nask.mobywatel",
    "pl.plksa.portalpasazera",
    "pkp.ic.eicmobile",
    "pl.tmobile.miboa",
    "com.xtb.xmobile2",
    "com.spacehey.app",
    "org.mozilla.firefox",
    "org.fdroid.fdroid",
    "ru.playsoftware.j2meloader",
    "com.cats22.megane2obd",
    "com.simplemobiletools.flashlight",
    "com.revanced.net.revancedmanager",
    "com.google.android.apps.docs",
    "com.google.android.apps.books",
    "com.google.android.apps.photosgo",
    "com.google.android.apps.maps"
)

foreach ($app in $restrictedApps) {
    adb shell cmd appops set $app RUN_IN_BACKGROUND allow
    adb shell cmd appops set $app RUN_ANY_IN_BACKGROUND allow
    adb shell am set-standby-bucket $app active
}

Write-Host "`nGotowe! Uruchom ponownie telefon, aby w pelni przywrocic wszystkie uslugi." -ForegroundColor Green
