# FullySparksRPG-M 0.2.23 for Windows

Download the Windows x64 executable or extract the portable ZIP and launch
the executable inside it. No game installer or separate .NET installation
is required. The app targets Windows 10 and 11 x64 and requires Microsoft's
[Evergreen WebView2 Runtime](https://developer.microsoft.com/microsoft-edge/webview2/).
The game runs offline and uses WebGL hardware acceleration where WebView2
and the graphics driver support it.

- Use **WASD** or the **arrow keys** to walk in 3D scenes. Hold the on-screen
  arrows with the mouse to walk, or drag the scene to turn.
- Click an action or focus it with **Tab** and activate it with **Enter** or
  **Space**.
- Press **F11** to toggle fullscreen and **Esc** to return to a window.
- Progress through levels 1–50 on Easy, Medium or Hard. The game saves level,
  campaign completion, gold, difficulty, graphics and the selected ad mode
  between launches. A relaunch starts at the Lantern Post for the saved level.
- Saves live in the WebView2 profile at
  `%LOCALAPPDATA%\FullySparksRPG-M\WebView2`. Moving the executable or extracting
  a new copy on the same Windows account uses the same profile.

## Android and AdMob

The native Windows executable includes offline house promotions and makes
zero AdMob requests. Classic and Rotation settings are retained. Their AdMob
behavior applies to the Android build, which has its own save data and
continues to build from the Android APK workflow.

For live ads on Windows, the Android edition can be submitted to
[Google Play Games on PC](https://developer.android.com/games/playgames/development-submit)
as an Android game. This requires Play Console eligibility, a compatible Android
build, review and distribution on that platform. Confirm production ad serving
and mediation support for the game with the ad network before rollout. The
[PC advertising guidance](https://developer.android.com/games/playgames/ad-guidance)
covers the Android runtime route. For development on Windows, use a Google Play
Android Studio emulator and the
[AdMob test ads workflow](https://developers.google.com/admob/android/test-ads).
Android emulators are automatically treated as test devices.

## Build

On an x64 Windows machine with the .NET 10 SDK, run
`./windows/build.ps1 -SmokeTest` from the checkout. The smoke test needs WebView2
and a Windows user session. It launches the packaged executable twice with an
isolated profile and checks startup, a game action, fullscreen and save
restoration. The EXE and ZIP appear in `windows/bin/dist` and are uploaded by
the Windows PC workflow alongside SHA-256 checksums and build metadata.

## Verify a CI build

Use `Get-FileHash <file> -Algorithm SHA256` and compare with
`SHA256SUMS.txt`. For branch and manually dispatched builds, verify
the GitHub provenance using the GitHub CLI:

```powershell
gh attestation verify <file> -R ANNIX-AMMU/SparksFullyRPG-M
```

GitHub provenance identifies the build workflow and source commit. The
EXE has Windows product and version metadata and is Authenticode unsigned.
