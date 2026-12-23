# PaperDesk Bridge v1.6.1 — 100% Native Kindle Settings & Alerts App

A tiny, 100% open-source Android app combining **100% native Kindle dashboard settings** (no WebView, zero horizontal swiping — Clock, Display, Alerts & More tabs syncing straight to your Kindle's local Wi-Fi JSON API) with notifications, Incoming Call overlays, Meeting reminders, Today's Calendar Agenda, live Phone Battery & Charging Alerts (100% Charged / Low Battery), and Now Playing Music/Podcast controls (Prev / Play-Pause / Next) over **home Wi-Fi only**.

## Security & Privacy Guarantees (Easy to Audit)
Read the entire app across 4 tiny Kotlin files:
- `app/src/main/java/com/paperdesk/bridge/LanGuard.kt`
  - Hard-blocks every non-private IP/domain — **only** allows `192.168.x.x`, `10.x.x.x`, and `172.16-31.x.x`.
  - Blocks OTP, 2FA, verification codes, and banking/authenticator apps before anything leaves your phone.
- `app/src/main/java/com/paperdesk/bridge/PaperDeskNotificationListener.kt`
  - Strict opt-in app allowlist (forwards **zero** apps until you choose them).
  - Detects Incoming Calls (auto-clears when ringing ends), Calendar Meeting Reminders, optional Today's Calendar Agenda sync (`POST /api/calendar` — requires opt-in Calendar permission), Phone Battery % + Charging status (`POST /api/phone-battery`), and active Now Playing media sessions (with Prev / Play-Pause / Next remote control from your Kindle).
  - Wi-Fi-only guard (never runs on mobile data).
- `app/src/main/java/com/paperdesk/bridge/MainActivity.kt`
  - Two native tabs: **Alerts** (pairing, app allowlist, sync toggles) and **Kindle Settings** (100% native Clock, Display, Alerts & More cards talking directly to `GET/POST /api/config` on your Kindle — works cleanly on every phone size with zero horizontal scrolling).
  - Pre-filled with your PaperDesk pairing token and port (`8088`).
  - Zero WebView, zero analytics, zero ads, zero Google Play Services, zero third-party networking libraries.

---

## How to Build the APK

### Option A: Build APK for Free on GitHub (No Software to Install)
1. Create a new **private** repository on GitHub (e.g. `paperdesk-bridge`).
2. Unzip this folder and upload all files (including `.github/workflows/build-apk.yml`) to the repo.
3. Open the **Actions** tab on GitHub — the **Build PaperDesk Bridge APK** workflow runs automatically (~2 minutes).
4. Click the finished run → download **PaperDesk-Bridge-APK** → transfer `app-debug.apk` to your Android phone and tap to install.

### Option B: Build Locally in Android Studio
1. Open this folder in **Android Studio**.
2. Wait for Gradle sync to finish.
3. Click **Build → Build Bundle(s) / APK(s) → Build APK(s)** (or press **Run** with your phone connected via USB).
4. Install `app/build/outputs/apk/debug/app-debug.apk` on your phone.

---

## First-Time Setup on Phone
1. Open **PaperDesk Bridge** on your Android phone.
2. Tap **Open Android Notification Access** and enable **PaperDesk Bridge**.
3. Enter your **Kindle Local IP** (shown on your Kindle's PaperDesk settings screen). Your port (`8088`) and pairing token are already pre-filled.
4. Tap **Save Kindle Settings** → **Send Test Alert to Kindle**.
5. Tap **Choose Allowed Apps** and tick only the apps you want (e.g., WhatsApp, Slack, Calendar).
