---
title: BRAVO COMMS — Android app (native build)
author: SVINTWHITE_BRAVO
---

# BRAVO COMMS: the Android app

This folder is the native Android project. It wraps the BRAVO COMMS web app and adds the three things a website can't do:

1. **Set as default dialler.** All calls, in and out, run through BRAVO COMMS' own call screen: answer, hang up, mute, speaker, keypad and a live timer.
2. **Display over other apps.** A floating BRAVO COMMS bubble with a call timer stays on screen during a call. Tap it to go back to the call. Drag it anywhere.
3. **Microphone and phone permissions.** The app asks for these properly, and voice notes in Call Center work.

It also adds:
- phone notifications for tasks, airtime and messages
- PDFs and Excel files saved straight to **Downloads/BRAVO COMMS**
- tapping a phone number anywhere on the phone opens Call Center with that number filled in

> **Status:** written and syntax-checked, but **not yet built or tested on a phone**, because the Android build tools couldn't be downloaded in the workspace. Expect your developer to spend an afternoon building it, testing it on two or three phones and fixing small issues.

## Easiest: let GitHub build the APK (no Android Studio, about 20 minutes)

1. Sign up free at **github.com**. Click **+ → New repository** and name it `bravo-comms-android`. Make it **Private** and create it.
2. On the new repository page, click **uploading an existing file**.
   - Drag in **everything inside this `android` folder**, including the hidden `.github` folder. On Windows, turn on **View → Show → Hidden items** first so you can see it.
   - Click **Commit changes**.
3. **Add the signing key** from `BRAVO-COMMS-signing-key.txt`:
   - Go to **Settings → Secrets and variables → Actions → New repository secret**.
   - Add the 4 secrets exactly as named in that file.
   - This key signs every version, so phones can update the app without uninstalling it. Keep the file safe, for example in a private Google Drive folder.
4. **Set your live link:** on the same page, open the **Variables** tab → **New repository variable**. Name it `APP_URL`; the value is your live link (e.g. `https://bravo-comms.pages.dev/`).
5. **Build:** go to **Actions → Build BRAVO COMMS APK → Run workflow**, paste your live link and click **Run**. It takes about 5–8 minutes.
6. **Download:** open the finished run (green tick). Under **Artifacts**, download **BRAVO-COMMS-APK**. Unzip it to get `BRAVO-COMMS-1.0.N.apk`.
7. **Share** the APK on WhatsApp. Staff tap it, allow "Install unknown apps" once, and install.

**If the build fails (red cross):** open it, click the failed step and copy the error lines.

**Updates:** web updates reach the app automatically. Rebuild the APK only when this Android code changes. Each upload to the repository builds a new version.

## What your developer needs (to build on a computer instead)

- **Android Studio** (free, latest version) on Windows or Mac
- A test Android phone, Android 8 or newer, with a SIM card
- The live web address of BRAVO COMMS (your Netlify or Cloudflare link)

## Build steps

1. Open **Android Studio → Open** and pick this `android` folder. Let it sync. It downloads Gradle and the libraries the first time, which takes about 10 minutes.
   - If it asks to create the Gradle wrapper or upgrade the Android Gradle Plugin, say yes.
2. Open `app/build.gradle.kts` and change `APP_URL` to your live address. Keep the trailing `/`.
3. Plug in the phone with USB debugging on, then press **Run ▶**.
4. On the phone:
   - Sign in.
   - Open **Call Center** and use the permission card: **Microphone → Allow**, **Phone alerts → Allow**, **Default dialler → Set** (choose BRAVO COMMS), **Display over other apps → Allow** (switch it on and come back).
   - Make a test call from the queue. Check that the call screen and bubble appear, and that after hanging up Call Center shows "Call ended · 0:42 — pick the outcome" with the right talk time.
5. **Release APK:** **Build → Generate Signed App Bundle / APK → APK**. Create a new signing key and **keep the key file and passwords safe on Drive**, because every future update needs the same key. Share the APK on WhatsApp; staff tap it and allow "Install unknown apps" once.
6. **Play Store (optional):** build an **App Bundle (.aab)** instead and upload it.
   - Google reviews apps that ask to be the default dialler, so in the Play Console permissions form state that it is a call-centre dialler for Bravo's own staff.
   - Sharing the APK directly avoids that review.

## How the pieces fit

| File | What it does |
|---|---|
| `MainActivity.kt` | Opens the web app full-screen. Handles the microphone permission for the web page, file uploads, `tel:` links and the back button. |
| `NativeBridge.kt` | `window.BravoNative`, the link the web app already calls: `deviceId`, `deviceName`, `isDefaultDialer`, `requestDefaultDialer`, `canDrawOverlays`, `requestOverlay`, `placeCall`, `notificationsEnabled`, `requestNotifications`, `notify`, `saveFile`. |
| `BravoInCallService.kt` | Android hands every call to this service once BRAVO COMMS is the default dialler. |
| `CallManager.kt` | Tracks the current call and its talk time. When the call ends, it tells the web app: `window.onNativeCall({state:'ended', talkSeconds})`. |
| `CallActivity.kt` | The in-call screen. |
| `OverlayService.kt` | The floating bubble shown during calls. |
| `Notifications.kt` | The ringing screen for incoming calls (full-screen), the ongoing-call notice, and app alerts. |

**Updates:** almost everything lives in the web app. When you update the website, every phone gets the change the next time the app opens, with no new APK. You only rebuild the APK when this native code changes.

## Things to check while testing

- **Xiaomi, Tecno, Infinix, itel phones:** some hide "Display over other apps" or stop background services to save battery. Set BRAVO COMMS' battery setting to **No restrictions**.
- **Dual-SIM phones:** calls use the phone's default SIM for calls. If staff need to pick a SIM per call, that's a small addition: show a SIM choice and pass a `PhoneAccountHandle` to `placeCall`.
- **Default-dialler role:** while BRAVO COMMS is the default dialler, staff's personal calls also go through it. They can switch back any time under **Settings → Apps → Default apps → Phone app**.
- **Call recording** isn't included. Android blocks recording the other side of a call for normal apps.

*Prepared by David Shokoya · SVINTWHITE Consultancy & Technologies, for Bravo AEMS.*

## Push alerts (Firebase) — round 5

The app can now receive alerts when it is closed: announcements ring like an alarm, approvals and airtime arrive straight away.

1. In GitHub → your repository → **Settings → Secrets and variables → Actions**, add a secret `GOOGLE_SERVICES_JSON` with the whole contents of the `google-services.json` file from Firebase (Step 10 of the setup guide).
2. Run **Build BRAVO COMMS APK**. The log says "Firebase push switched on". Without the secret, the app still builds and works — just without closed-app alerts.

Never commit `google-services.json` to the repository; it is in `.gitignore`.

## Inbound calls

Once BRAVO COMMS is the default phone app, every call in and out goes through it. The web app hands the phone a small copy of the call partner's own contact list (name, LGA, ward, PU, gender, age, occupation, group, last outcome), so the ringing screen shows who is calling even offline. Files: `ContactBook.kt`, `CallActivity.kt`, `Notifications.kt`.
