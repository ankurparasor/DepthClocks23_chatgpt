# Depth Clock — Galaxy S23 live wallpaper

A native Kotlin Android starter project that creates a layered photo clock wallpaper:
- Select a photo from the device.
- ML Kit Subject Segmentation runs on-device and creates a foreground layer.
- The wallpaper draws background → custom clock → foreground subject.
- Rotation-vector sensor input adds smoothed parallax while the wallpaper is visible.
- Frosted-glass and embossed clock treatments.
- GitHub Actions builds a debug APK.

## Important platform limitations

Android's `WallpaperService` renders the wallpaper behind the system UI. It cannot replace Samsung One UI's secure lockscreen or control the system clock. The clock in this project is drawn into the wallpaper, so Samsung's own clock may still appear on top. Hide/minimize the One UI clock only if your installed One UI version exposes that customization.

Wallpaper visibility is controlled by Android. The service registers motion sensors while Android reports the wallpaper as visible; this can include launcher visibility, not strictly lockscreen-only visibility. The app does not request location, camera, contacts, or network permissions. ML Kit's subject segmentation model is supplied by Google Play services and may need a one-time model download.

The current preview is a simplified editor preview. Final depth ordering and motion are rendered by the live wallpaper engine. ML subject segmentation works best with a clearly separated, well-lit subject; it is not a general-purpose perfect cutout tool for every object/photo.

## Build locally

1. Install Android Studio and JDK 17.
2. Open this folder in Android Studio.
3. Let Gradle sync and install the Android SDK platform 36 if prompted.
4. Build with `gradle :app:assembleDebug` (or use Android Studio's Build > Build APK).
5. APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Build with GitHub

1. Create a new GitHub repository.
2. Upload/push the contents of this project to the repository's `main` branch.
3. Open **Actions**. The workflow named **Build Android APK** runs automatically.
4. Open the latest successful run and download the `depth-clock-debug-apk` artifact.
5. Extract `app-debug.apk`, transfer it to the Galaxy S23, and install it. Android may ask you to allow installs from the browser/file manager you used.

You can also run the workflow manually from Actions → Build Android APK → Run workflow.

## Apply it

1. Open Depth Clock and choose a photo.
2. Wait for "Depth layers ready".
3. Choose Frosted glass or Embossed and adjust parallax.
4. Tap **Set as live wallpaper**.
5. In Android's wallpaper chooser, apply it to the lock screen if that option is offered.

## Current implementation notes

- Foreground and background images are stored privately under the app's internal files directory.
- The segmenter is invoked on a worker thread; image data stays on-device.
- Motion is smoothed with interpolation to reduce jitter.
- A slight zoom prevents exposed edges during tilt.
- This is an initial functional foundation, not a production-finished app. Test segmentation on a range of photos and tune the composition for the S23's actual lockscreen crop.

## Next engineering milestones

- Add manual subject-mask refinement for photos the automatic model gets wrong.
- Add clock position/size controls and automatic composition scoring.
- Improve preview to match wallpaper crop and depth layers exactly.
- Add a shader-based glass refraction/highlight and photo-grain matching.
- Profile sensor/render scheduling on the S23 and reduce redraw rate after motion settles.
- Test Samsung One UI lockscreen behavior on the target device.
