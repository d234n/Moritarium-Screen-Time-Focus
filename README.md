# Moritarium (v0.1 Beta)

**Moritarium** is a modern Android digital wellbeing and screen-time management app built with **Kotlin**, **Jetpack Compose**, and **Supabase**. It helps you stay focused, limit distracting apps, and grow a virtual forest through healthy daily habits.

---

## Key Features

* **Screen Time Dashboard:** Track daily screen usage, compare trends with yesterday, inspect weekly usage charts, and view your most-used applications.
* **App Shield:** Set daily time limits for specific apps. Once the limit is reached, Moritarium automatically closes the app and displays a block screen.
* **Strict Mode:** Lock your Shield settings once daily usage reaches 50% or more to prevent impulsive timer extensions.
* **Forest Calendar & Streaks:** Grow trees (`ic_tree` and `ic_banyan`) on days you respect your app limits, and track your long-term progress in a monthly calendar.
* **Store & Cobalt Seed:** Unlock rare Cobalt Blue Trees (`ic_pine`) on challenging days via the in-app store *(currently running in Sandbox mode for v0.1 Beta)*.
* **Cloud Sync & Customization:** Sync your profile, avatar, streak history, Dark Mode, and bilingual interface (English & Indonesian) across sessions via Supabase.

---

## Tech Stack

* **Language:** Kotlin
* **UI Framework:** Jetpack Compose (Material 3)
* **Backend & Auth:** Supabase (PostgreSQL, Auth, Storage)
* **Android APIs:** `UsageStatsManager`, Foreground Service, System Alert Window (Overlay)

---

## How to Build from Source

If you want to clone and build this project locally in Android Studio:

1. Clone this repository.
2. Create a free project on **Supabase** and set up the required tables (`users`, `shields`, `daily_app_usages`, `forest_calendar_logs`, `store_items`, `store_transactions`) and the `avatars` storage bucket.
3. Open `local.properties` in the root directory of the project and add your Supabase credentials:
   ```properties
   SUPABASE_URL="your_supabase_project_url"
   SUPABASE_ANON_KEY="your_supabase_publishable_key"
   ```
4. Sync Gradle and run the app on an Android device (Android 8.0+ recommended).

---

## Required Permissions (For Beta Testers)

To work properly, Moritarium requires two permissions on your Android device:
1. **Usage Access (`PACKAGE_USAGE_STATS`):** To measure daily app usage accurately.
2. **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`):** To automatically block apps when their daily Shield timer runs out.

---

## Disclaimer

This is an early **v0.1 Beta** release intended for testing and feedback. Store transactions currently operate in **Sandbox mode** (no real money is charged).
