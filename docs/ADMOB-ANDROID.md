# Android AdMob integration

Application: FullySparksRPG-M

This is an integration scaffold, not a complete game. Merge these snippets into the actual Android application when its source is available.

## Gradle
Use google() and mavenCentral(), minSdk 24 or higher and compileSdk 35 or higher.
```kotlin
dependencies {
    implementation("com.google.android.gms:play-services-ads:25.5.0")
}
```

## Manifest
Inside the application element:
```xml
<meta-data android:name="com.google.android.gms.ads.APPLICATION_ID"
    android:value="ca-app-pub-7684498248183084~5032905528" />
```
Use Google's sample app ID ca-app-pub-3940256099942544~3347511713 in debug builds.

## Banner integration (Kotlin)
Call only after UMP consent information has been updated and canRequestAds() is true, and any age-related request flags are configured. Initialize MobileAds once per process, off the UI thread, and wait for completion before invoking this function on the main thread. Pass a dedicated, measured FrameLayout on a menu screen, away from game controls.

```kotlin
fun attachBanner(activity: android.app.Activity,
    container: android.widget.FrameLayout,
    production: Boolean = false): com.google.android.gms.ads.AdView {
    check(container.width > 0)
    check(container.childCount == 0)
    val width = (container.width / container.resources.displayMetrics.density).toInt()
    val ad = com.google.android.gms.ads.AdView(activity)
    ad.adUnitId = if (production) "ca-app-pub-7684498248183084/7043912614"
        else "ca-app-pub-3940256099942544/9214589741"
    ad.setAdSize(com.google.android.gms.ads.AdSize.getLargeAnchoredAdaptiveBannerAdSize(activity, width))
    container.addView(ad)
    ad.loadAd(com.google.android.gms.ads.AdRequest.Builder().build())
    return ad
}
```

Keep the returned view; pause/resume with the activity, and remove and destroy it when leaving the screen. Do not request ads on a timer or overlap interactive controls. Use test ads during development. Configure UMP privacy messages and privacy options, verify audience classification, app readiness and app-ads.txt before enabling production. No live requests are enabled by this scaffold.

## References
- https://developers.google.com/admob/android/quick-start
- https://developers.google.com/admob/android/banner
- https://developers.google.com/admob/android/privacy
- https://support.google.com/admob/answer/6128543

## Validation
Pending actual Android project, Gradle compilation, device testing, consent configuration and publisher approval.
