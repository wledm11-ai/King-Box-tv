# KING BOX — Android / Android TV app

A full-screen shell around the published KING BOX site, for Android TV boxes, Google TV and phones.

## Open in Android Studio
1. File > Open, choose this folder, wait for the sync to finish.
2. Run on a device, or Build > Build APK(s).

## Change the site address
`app/src/main/res/values/strings.xml` > `app_url`.

## What the app adds over the browser
- Appears on the TV home screen (banner + launcher entry) and works with the remote's Back button.
- Fetches the provider's addresses from the device itself (`/native-relay`), so http providers
  and providers that refuse hosted servers work.
