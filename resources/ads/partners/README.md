# Ad partners

[registry.json](registry.json) documents the existing Android integration. The app
does not read this registry or ship it as a runtime asset.

- **Google AdMob** is the ad network configured in source. The fallback
  interstitial is another AdMob unit, not a second network.
- **Google UMP** handles Google consent messages; it is not an ad seller.
- **House promotions** are local game tips, not third-party ads.

For a proposed partner, record the platform, placements, official SDK and
privacy documentation, data collected, consent behavior, and authorized seller
record. Keep it marked proposed until the integration and account requirements
are verified. Do not put API keys, signing material, or device identifiers here.
The repository root `app-ads.txt` is the seller-file source; don't duplicate or
add seller records here.
