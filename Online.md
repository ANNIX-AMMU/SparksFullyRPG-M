# FullySparks RPG-M: Online ads

This page documents the Android AdMob implementation. The Windows and browser editions and the lightweight Android build use offline house promotions instead. Configured in source does not mean verified in a published APK.

## Implemented placements

| Placement | Where and when it can appear | Debug build |
| --- | --- | --- |
| Adaptive banner | In the Android update area while the app is foregrounded and ads are allowed and playing | Official Google test banner |
| App-open | Can appear after returning from at least 60 seconds in the background, outside Rotation mode, if an ad is ready and eligible | Off |
| Replay interstitial | Preloads after combat and can show on eligible **Play again** or **Try again** transitions; availability and cooldown apply | Off |
| Fallback interstitial | Another AdMob unit, tried after a primary load failure; not a second network | Off |
| Rewarded interstitial | Player chooses **Watch ad** for a temporary in-game gold boost; the game grants the reward from the SDK callback | Off |
| House promotions | Offline tips, shown at Lantern Post and dismissible; no network ad request or paid impression | Included |

Placement IDs and build flags live in [the Android Gradle project](android/admob/build.gradle). Request, display, and retry logic live in [AdsController](android/admob/src/main/java/com/annixammu/sparksfullyrpg/AdsController.java).

## Privacy and measurement

- An app-level **Allow / Deny** choice comes first. Allow starts the Google UMP consent flow; ad requests still require the SDK's permission. Deny leaves gameplay available without requesting online ads from the game.
- **Privacy choices** lets players change the app-level setting. Denying clears the local ad counters and discards cached ads. Google ad privacy options are shown when required by UMP.
- The [local event tags](android/AdEventTags.java) count SDK-confirmed banner, app-open, replay, and rewarded impressions plus earned in-game rewards. They stay in memory for the session. The separate interstitial USD display reflects eligible SDK paid callbacks; it is not a payout statement.
- The app sends no custom conversion or attribution events. The tap-to-reveal Android ID in the footer is an on-device diagnostic and is not passed to the ad controller.
- [Google AdMob](resources/ads/partners/README.md) is the only third-party ad network configured here. The [partner registry](resources/ads/partners/registry.json) is documentation, not runtime configuration. The [root seller file](app-ads.txt) is unchanged.

## New placements proposed, not enabled

| Proposal | Where it would go | Guardrail |
| --- | --- | --- |
| [Opt-in rewarded video](https://developers.google.com/admob/android/rewarded) | Optional hint or cosmetic trial at Lantern Post | Show the exact reward before the player opts in. Grant it once from the SDK's earned-reward callback. |
| [Native sponsored card](https://developers.google.com/admob/android/native) | Separate card on the camp or extras screen | Clearly label it as an ad and keep it away from gameplay controls. |
| Chapter-end interstitial | A chapter results screen after rewards are delivered | Use as an alternative to the replay ad, not in addition to it. Suppress when another fullscreen ad recently appeared. |
| New offline house creative | A rotating new quest tip in the existing Lantern Post slot | No SDK, tracking, network request, or paid impression. |

## Proposed Android mediation partners

These are candidates for AdMob mediation, not existing partners. No adapters, account agreements, seller records, or demand sources were added. Confirm compatible SDK and adapter versions, app approval, consent handling and applicable seller records before enabling a single placement. Use a test device and verify that denying or revoking consent prevents requests from the app. Keep each new integration separately switchable so it can be rolled back.

| Candidate | First placement to test | Notes |
| --- | --- | --- |
| [Unity Ads](https://developers.google.com/admob/android/mediation/unity) | Opt-in rewarded video | Start here for a single game placement. Verify the earned reward, dismissal without reward, and AdMob-only fallback. |
| [AppLovin](https://developers.google.com/admob/android/mediation/applovin) | Rewarded video as an alternative pilot | Do not assume support for the existing adaptive banner; Google's guide lists banner restrictions. |
| [Liftoff Monetize](https://developers.google.com/admob/android/mediation/liftoff-monetize) | A separate rewarded or rewarded-interstitial test | Google documents both formats for this adapter. Test one at a time rather than stacking them. |

Recommended first rollout: **one opt-in rewarded placement with Unity Ads in test mode**. Verify consent and rewards first, then compare fill rate, crashes, and player drop-off against AdMob alone before considering a production change. Track real activity only; do not use the Android ID to attribute ads or rewards.

## Release checks

1. On a fresh install, confirm **Deny** leaves gameplay available. Reopen and confirm the choice persists.
2. Tap **Allow** and exercise the required Google consent flow with test ads. Verify ad requests stay off if the consent check fails.
3. Revoke permission while an ad is loaded. Verify cached ads are discarded, counters clear, and a late callback does not add a count.
4. Test replay timing, background/resume, and opt-in rewards with test ads. Debug builds only enable the test banner by default.
5. Check the merged manifest, the app's published privacy disclosures, and the store-listed developer website's seller file before publishing a release.

See also: [ad resources](resources/ads/README.md), [placement references](resources/ads/reference/placements.md), and [Google UMP setup](https://developers.google.com/admob/android/privacy).
