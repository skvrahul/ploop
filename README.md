<p align="center">
  <img src="docs/images/banner.png" alt="ploop — open source companion for Polar Loop" width="860" />
</p>

<p align="center">
  <a href="https://github.com/skvrahul/ploop/releases/latest"><img src="https://img.shields.io/badge/release-v0.1.1-7DE2B5?labelColor=101618&logo=github" alt="Latest release v0.1.1" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-7DE2B5?labelColor=101618" alt="MIT license" /></a>
  <img src="https://img.shields.io/badge/platform-Android-7DE2B5?labelColor=101618" alt="Android" />
  <img src="https://img.shields.io/badge/data-you%20own%20it-7DE2B5?labelColor=101618" alt="You own the data" />
  <img src="https://img.shields.io/badge/subscriptions-never-7DE2B5?labelColor=101618" alt="No subscriptions ever" />
  <img src="https://img.shields.io/badge/AI-optional-7DE2B5?labelColor=101618" alt="Optional AI" />
</p>

<p align="center">
  <b>Open source companion for Polar Loop.</b><br />
  You own the data. No subscriptions. Ever.<br />
  Know how you're doing. Understand why. Make a better next decision.
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> ·
  <a href="#philosophy">Philosophy</a> ·
  <a href="#features">Features</a> ·
  <a href="#build">Build</a> ·
  <a href="#contributing">Contributing</a>
</p>

> [!WARNING]
> **This is a vibe-coded app.** The code was written with AI assistance and is provided as-is, with **no guarantees and no warranties**. It is not a medical device, not affiliated with Polar, and not a substitute for Polar Flow.

> [!IMPORTANT]
> Hardware support has been **tested only on the author's Polar Loop Gen 2**, the 2025 screenless Polar Loop. Other phones, firmware versions, and Loop revisions are untested. **Your mileage may vary.**

---

## Screenshots

<p align="center">
  <img src="docs/images/gallery.png" alt="ploop screens: Today, Recovery, Sleep, Load, and Trends, shown with labeled sample data" width="960" />
</p>

<p align="center">
  Screens use clearly labeled <b>sample data</b>, not a real person's nights.
</p>

| Today | Recovery | Sleep |
| :---: | :---: | :---: |
| <img src="docs/screenshots/today.png" alt="Today screen with recovery, sleep, and load" width="220" /> | <img src="docs/screenshots/recovery.png" alt="Recovery detail with HRV, resting heart rate, and sleep drivers" width="220" /> | <img src="docs/screenshots/sleep.png" alt="Sleep detail with duration, target, and stages" width="220" /> |

| Load | Trends | Settings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/load.png" alt="Load detail with TRIMP, steps, and heart rate" width="220" /> | <img src="docs/screenshots/trends.png" alt="Trends chart for recovery over 30 days" width="220" /> | <img src="docs/screenshots/settings.png" alt="Settings for device, sync, and personal targets" width="220" /> |

---

## Philosophy

ploop is meant to be open source and easy to live with.

- **You own the data.** The app does not. Nights, scores, and the journal stay on the phone. You decide if and where anything is exported or synced.
- **The basics work without AI.** Recovery, sleep, and load come from local algorithms. Optional intelligence can come later with a bring-your-own-token model. If you never add a key, the app still has to be useful.
- **No subscription.** No account wall, no locked scores, no paid tier for the core loop.
- **Evidence stays visible.** A glance answers how you are doing. A tap answers why. Formulas are inspectable.

---

## Features

- Pair and sync the 2025 screenless Polar Loop over Bluetooth, using Polar's BLE SDK
- Daily **Recovery**, **Sleep**, and **Load** with the readings that produced them
- Trends for 7, 30, and 90 days
- Local SQLite record, JSON export and import, and on-device delete
- Sample nights for preview, always labeled as sample
- Dark and light themes
- Wellness framing only: no diagnosis, no SpO2, no ECG claims

Recovery stays blank until 3 valid nights are on file. Sleep stages are labeled as the Polar device algorithm. Scores are ploop's formulas, not WHOOP's and not Polar Nightly Recharge.

---

## Upcoming

- Optional AI coach and suggestions, using a bring-your-own-token model
- Better data management, including Google Drive and other storage connectors
- Richer daily logging for habits and events such as diet, alcohol, and the rest of the day

Until those land, export is the way to keep a copy outside the phone. Google Drive is marked planned in Settings and is not active in v0.

---

## Build

JDK 21 and Android SDK 35.

```sh
git clone https://github.com/skvrahul/ploop.git
cd ploop
./gradlew :androidApp:assembleDebug
```

The debug APK is `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

Open the project in Android Studio to install it on a phone. Pairing is one phone at a time. If the Loop is still bonded to Polar Flow, it will not connect here until that peer lets go.

Sync reads sleep, Nightly Recharge, steps, activity, heart rate, and sessions through Polar BLE SDK 9.0.0. It does not delete data on the band.

This is the 2025 screenless Polar Loop that current SDK docs call Loop Gen 2. The older Polar Loop 2 is a different device.

## Releases

Pushing a tag named `vMAJOR.MINOR.PATCH` builds a release APK and publishes it on GitHub Releases.

```sh
git tag v0.1.0
git push origin v0.1.0
```

The workflow runs unit tests, stamps the tag into `versionName`, and attaches `ploop-v0.1.0.apk` plus a SHA-256 checksum.

Until these repository secrets exist, the APK is signed with the debug key so it can still be sideloaded:

- `PLOOP_KEYSTORE_BASE64`
- `PLOOP_KEYSTORE_PASSWORD`
- `PLOOP_KEY_ALIAS`
- `PLOOP_KEY_PASSWORD`

A debug-signed APK cannot later update in place over a release-signed build. Add the secrets before the first public install if you want upgrades to keep working.

---

## Data

SQLite on the phone is the record (`ploop.db`). Scores stay on the phone. Sample nights are opt-in. Export writes a JSON file you control.

---

## Contributing

Feature requests, issues, bugs, and pull requests are very welcome.

See [CONTRIBUTING.md](CONTRIBUTING.md). For UI work, follow [DESIGN_GUIDELINES.md](DESIGN_GUIDELINES.md).

---

## Disclaimer

ploop is fitness and wellness software. It does not diagnose, detect disease, or tell you what treatment to take.

The project is provided under the [MIT License](LICENSE) **as is**, without warranty of any kind. Use it at your own risk.

Polar BLE SDK use is covered by Polar's own license. See [NOTICE](NOTICE).

<p align="center">
  <img src="docs/images/icon.png" alt="ploop icon" width="72" />
</p>
