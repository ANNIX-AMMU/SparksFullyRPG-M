# House promotions

`house-ads.js` contains the two offline creatives for the Lantern Post
opening screen. Edit the title, copy, action, and details fields to change
the promotions. The slot hides during gameplay and dismissal lasts for
the current page session.

The promotions have no advertising network integration, tracking, or
external requests. Android packages the script with the game.

## AdMob Android build

The Gradle project in `android/admob` adds Google Mobile Ads and User
Messaging Platform. It uses the app ID configured in the Android manifest.
The browser build and the lightweight Android build continue to use house
promotions.

This APK requires Android 7.0 or later. Build with JDK 17 or later, Gradle 8.13, Android SDK platform 36, and Android
Build Tools 35.0.0:

```sh
gradle -p android/admob assembleDebug
```

Debug APKs ship the SDK with ad requests disabled. A production interstitial
unit is supported in a release build:

```sh
gradle -p android/admob assembleRelease -PadmobInterstitialUnit=YOUR_INTERSTITIAL_UNIT
```

Replace the placeholder with the interstitial ID from AdMob and sign the
release APK with the app's production key. The existing banner unit is
excluded from this placement. Publish applicable consent messages in
AdMob's Privacy & messaging settings.

The app requests consent information before loading ads and exposes privacy
options when required. A loaded interstitial is eligible only on **Play
again** after a victory, after at least three completed quests and with a
three-minute minimum between displays in the same activity.

## Authorized seller file

Deploy the repository's `app-ads.txt` to the root of the public developer
website listed for the app in its store listing. Check that
`https://<developer-domain>/app-ads.txt` returns the file. AdMob uses the
store listing to discover the website.
