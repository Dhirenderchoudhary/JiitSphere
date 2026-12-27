# JiitSphere for Android

Native Kotlin app with Jetpack Compose (Android 8.0+). It talks straight to the JiitSphere API and does not need the browser extension.

## Features

- Study material: filters, search, infinite scroll, in-app PDF preview and sharing
- Portal: attendance with target planner and daily record, grades and marks PDF, exams, subjects, fees, profile
- Sign in with Google through an in-app portal view, a link code from jiitsphere.com, or Try demo
- Light and dark themes that follow the system setting

## Build and test

```sh
cd android
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

The last command needs a running emulator or device. Unit tests cover the attendance, fee, money and date logic, decoding of real API responses and the login capture script. The instrumented test walks the demo flow end to end against the live API.

## Notes

- Sign in with Google loads the JIIT student portal in a web view and reads the login answer, as the extension does on desktop. Google may restrict embedded sign-in, so the link code is the fallback.
- The API is hosted on a free tier and the first request can take about 30 seconds.
