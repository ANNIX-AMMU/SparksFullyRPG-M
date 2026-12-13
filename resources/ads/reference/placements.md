# Android ad resources

| Resource | Where it lives |
|---|---|
| Offline game tips | `resources/ads/house-ads.js` |
| Ad placement configuration | `android/admob/build.gradle` |
| Ad lifecycle and SDK callbacks | `android/admob/src/main/java/com/annixammu/sparksfullyrpg/AdsController.java` |
| Allow/Deny and Privacy choices | `android/MainActivity.java` |
| On-device event counts | `android/AdEventTags.java` |
| Authorized seller record | Repository root `app-ads.txt` |

Before release, check first-launch Deny, Allow and any required UMP form,
revocation, and reopening after denial. Use SDK test ads to verify placements.
Keep SDK-confirmed ad impressions and earned in-game rewards distinct from
conversions or attribution. The local tag counters are neither sent to partners
nor a payout report.
