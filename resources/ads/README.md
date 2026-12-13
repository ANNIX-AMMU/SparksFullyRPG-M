# Ads resources and partners

- [Partner registry](partners/README.md) documents the configured Android network.
- [Placement and privacy references](reference/placements.md) map ad resources to source.
- These folders are documentation only and do not turn on any SDK or placement.

## House promotions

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

Debug APKs use a Google test banner; other ad placements are disabled. The privacy review branch builds a side-by-side AdMob preview (`com.annixammu.sparksfullyrpg.preview`) without production signing. Release builds use the
primary production interstitial unit ending in `/1545086653`, with
`/4597132115` as the fallback when the primary request fails:

```sh
gradle -p android/admob assembleRelease
```

Sign the release APK with the app's production key for store distribution.
To use a different production interstitial unit, set `-PadmobInterstitialUnit=YOUR_INTERSTITIAL_UNIT`. Publish applicable consent messages in
AdMob's Privacy & messaging settings.

The app shows an Allow/Deny notice before it starts the Google consent flow and exposes privacy options afterward. A loaded interstitial is eligible on **Play again**
after a victory or **Try again** after a defeat. A 30-second minimum
applies between successful displays. Failed loads try the fallback
unit and retry in the foreground with bounded backoff. Android Logcat reports
load and display errors under `WompAdMob`.

## Authorized seller file

Deploy the repository's `app-ads.txt` to the root of the public developer
website listed for the app in its store listing. Check that
`https://<developer-domain>/app-ads.txt` returns the file. AdMob uses the
store listing to discover the website.

The first interstitial load is requested when a fight ends, including a loss.
Loaded ads display at eligible replay transitions after either outcome.

The Ad Manager uses SDK impression and paid-event callbacks to report actual
session activity for both units. It ignores non-USD paid events, caps each USD
display and the combined total at $99,999.90, and caps successful displays at
99,999 per activity session. Enable impression-level ad revenue in AdMob to
receive paid-event values.

**Local session ad events** refreshes once a second while Ad Manager is open.
Totals are for the current activity session and use callbacks from the SDK.
