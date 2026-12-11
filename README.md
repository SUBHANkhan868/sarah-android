# Sarah - Personal AI Assistant for Android

Created by **Subhan**. Kotlin + Jetpack Compose + Material 3.

## Build
1. Open the `sarah-android/` folder in **Android Studio Ladybug (2024.2) or newer** (JDK 17).
2. Let Gradle sync (the wrapper properties point at Gradle 8.9; Android Studio downloads it for you).
3. Run on a physical device (API 26+). Speech recognition needs the Google app / Speech Services.
4. `Build > Build APK(s)` for a debug APK, or `./gradlew assembleDebug`.

## First launch
The wizard asks for: Gemini API key (https://aistudio.google.com/apikey) -> optional ElevenLabs key ->
permissions + optional root mode. All values can be changed later in Settings.

## Notes on Android security rules
* **Wake word / hands-free** run in a foreground *microphone* service. Android 14+ only allows starting it
  while the app is visible, so open Sarah once after a reboot.
* **Unlocking**: Sarah can wake the screen (and with root, swipe up to the PIN pad) but never enters your
  PIN / pattern / fingerprint.
* **Starting apps from the background** works best with "Display over other apps" granted (it exempts Sarah from
  background-activity-launch limits) or with Root mode on.
* **Brightness** needs the "Modify system settings" special permission (or root).
* Root mode only runs a fixed set of commands (`input keyevent`, `input tap/swipe`, `monkey`, `settings put system`,
  screen wake/sleep). Gemini can never execute arbitrary shell commands.
