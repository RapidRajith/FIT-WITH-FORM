# FIT-WITH-FORM Android

Open this directory as a Gradle project in Android Studio, or build it from PowerShell with JDK 17 or 21 and Android SDK Platform 35. The build uses Android Gradle Plugin 8.7.3 and the checked-in Gradle 8.9 wrapper. Both modules target Java 17 bytecode. Install Android SDK Build-Tools 34.0.0 through SDK Manager.

Set the SDK path through Android Studio, `ANDROID_HOME`, or `sdk.dir` in the local, ignored `android/local.properties` file. Use the same supported JDK in Android Studio's Gradle settings and `JAVA_HOME` for terminal builds.

```powershell
cd android
.\gradlew.bat :core:test :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The app module contains the launcher activity. The core module defines the Kotlin pose, repetition event, and analyzer contracts used by the upcoming replay and camera work.

The remaining scaffold milestone is shared Python and Kotlin pose replay. CameraX, the bundled MediaPipe model, and live workout screens are later phases. See the [implementation plan](../docs/superpowers/plans/2026-12-19-fit-with-form-android.md).
