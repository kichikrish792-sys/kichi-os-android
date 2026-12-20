# Kichi OS V1

Tap the app icon to open the bundled Kichi workspace. Tap **Apps**, or choose **Mixed reality → Camera + hands**, allow the camera and hold an open palm for two seconds. Point at an icon and pinch. Keep seated when using VR Box in landscape.

The local workspace contains the Kichi OS web build from [40b2551](https://github.com/kichikrish792-sys/kichi-os/commit/40b2551be0b1e756d81730ffec6ab381b4e8a4d5). The basic grid, notes, calculator, clock and local media start without downloading the page. Update Android System WebView for modern web APIs. Hand recognition and Spatial Memories download models on demand. Online videos and websites depend on network access and the provider's embed policy. When WebXR is unavailable inside WebView, use the optional **Try WebXR in browser** button on a supported phone.

**Settings → Phone apps** returns to the Android launcher. Home mode is optional under Android Settings → Apps → Default apps → Home app. Android runs installed apps normally. Hidden apps are hidden only from this launcher. Notes and settings are stored separately from browser data.

## Build

Use JDK 17, Gradle 8.9 and Android SDK 35. Run `gradle assembleDebug` or use the repository's APK workflow. The APK includes `app/src/main/assets/index.html`. Copy a reviewed web build into that path before shipping changes. Fresh debug builds can have different signing keys. Back up notes before removing an old installation.
