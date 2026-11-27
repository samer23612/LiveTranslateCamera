# Live Translate Camera — Android app (v0.1)

Point the camera at someone talking. Their speech is turned into text, translated
on screen as they speak, and the subtitles can be saved into the video.

## Get the APK — option A: GitHub (no software to install)

1. Create a free account at github.com, then click **New repository**
   (name it `live-translate-camera`, set it to Private, create it).
2. On the new repository page click **uploading an existing file**, drag in
   **everything inside this folder** (including the hidden `.github` folder —
   on a Mac press Cmd+Shift+. in Finder to see it), and click **Commit changes**.
   If the `.github` folder won't upload, create the file
   `.github/workflows/build-apk.yml` with **Add file › Create new file** and paste
   its contents.
3. Open the **Actions** tab. The "Build APK" job starts by itself (or click
   **Run workflow**). It takes about 5 minutes.
4. When it shows a green tick, open the run and download **LiveTranslate-apk**
   under *Artifacts*. Unzip it to get `app-debug.apk`.

## Get the APK — option B: Android Studio

1. Install Android Studio (free) from developer.android.com/studio.
2. **File › Open** and choose this folder. Let it finish syncing.
3. **Build › Build App Bundle(s) / APK(s) › Build APK(s)**.
   The file appears in `app/build/outputs/apk/debug/app-debug.apk`.
   Or plug in your phone with USB debugging on and press ▶ Run.

## Install on your phone

Copy `app-debug.apk` to the phone (email, Google Drive, USB), tap it, and allow
"Install unknown apps" when Android asks. Needs Android 10 or newer.

## How it works

| Part | Where |
|---|---|
| Screens and recording | `app/src/main/assets/index.html` (same UI as the web version) |
| Speech-to-text | `SpeechBridge.kt` — Android's built-in speech recognizer |
| Translation | `TranslateBridge.kt` — Google ML Kit, on-device; each language pack ~30 MB downloads once |
| Read aloud | `SpeechBridge.kt` — Android text-to-speech |
| Saving | `FileBridge.kt` — videos to Movies/LiveTranslate, subtitles to Download/LiveTranslate |

## Known limits of v0.1

- Speech recognition uses the phone's speech service (usually Google's). Some
  phones need internet for it unless an offline speech pack is installed
  (Settings › System › Languages › On-device speech recognition, varies by phone).
- Some phones play a short beep each time listening restarts.
- On some phones the microphone can't be shared: while recording, either the
  captions or the video's sound may stop. Test on your phone and tell me what
  happens — the fix is to record audio natively, which is the next step.
- This is a debug build for testing. The Play Store needs a signed release
  bundle (.aab), a privacy policy and Google Play Billing for the 14-day trial.
