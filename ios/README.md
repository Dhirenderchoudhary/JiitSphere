# JiitSphere for iOS

Native SwiftUI app (iOS 17+). It talks straight to the JiitSphere API and does not need the browser extension.

## Features

- Study material: filters, search, infinite scroll, in-app preview and sharing
- Portal: attendance with target planner and daily record, grades and marks PDF, exams, subjects, fees, profile
- Sign in with Google through an in-app portal view, a link code from jiitsphere.com, or Try demo

## Build and test

```sh
brew install xcodegen
cd ios
xcodegen generate
xcodebuild -project JiitSphere.xcodeproj -scheme JiitSphere \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro' test
```

Tests cover the attendance, fee and date logic, decoding of real API responses, the login capture script and an end to end demo flow.

## Notes

- Sign in with Google loads the JIIT student portal in a web view and reads the login answer, as the extension does on desktop. Google may restrict embedded sign-in, so the link code is the fallback.
- The API is hosted on a free tier and the first request can take about 30 seconds.
