<div align="center">

# PixGo

[简体中文](./README.md) | **English** | [日本語](./README.ja.md)

**Camera-to-phone import assistant**

USB wired import · FTP wireless receive · Browse & select · Queue transfer · History review

[GitHub](https://github.com/guliacer/PixGo) · [Highlights](#-highlights) · [Features](#-features) · [Quick start](#-quick-start) · [FAQ](#-faq)

[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-blue.svg)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-Apache%202.0-orange.svg)](LICENSE)

<br/>

<img src="./photo/01-home.webp" alt="PixGo home" width="360" />

<p><sub>
<strong>Home at a glance:</strong> one screen for USB connect, FTP receive, transferred photos, and connection tips.
Settings, permissions, and About stay in the top entries so they do not break the import flow.
</sub></p>

</div>

> 💚 **PixGo is open source — use it freely.**  
> Licensed under [Apache License 2.0](LICENSE). Prefer official APKs from [GitHub Releases](https://github.com/guliacer/PixGo/releases).  
> If you see paid installers from unknown channels, do not pay; verify against the official repository.

---

## ✨ Highlights

> **PixGo** folds connect, browse, receive, transfer, and history into one workflow so camera media lands on the phone quickly.

- 🔌 **Two import paths** — USB wired browse/import, or FTP wireless push; pick by scene
- 🗂️ **Local first** — files always save to the configured folder; auto-sync to the system gallery is optional and separate
- ⚡ **Resumable transfers** — batch queues, resume support, incremental skip of already imported files
- 🖼️ **Review later** — grid history, detail preview, light tools like rating and info

---

## 🚀 Features

Browse in daily-use order. Each module starts with capabilities, then screenshots.

### 🏠 Home & onboarding

- **One-screen entries** — USB connect, FTP receive, transferred photos
- **Connection tips** — cable permission and same-network FTP setup
- **Permission guide** — media, notifications, and USB access on demand

<img src="./photo/01-home.webp" alt="Home" width="360" />

<img src="./photo/02-permissions.webp" alt="Permissions" width="360" />

---

### 🔌 USB import

- **Three steps** — connect camera → select files → start import
- **Device coverage** — MTP / Mass Storage; common Sony / Canon / Nikon / DJI bodies
- **Grid multi-select** — photos, RAW, and video in one batch
- **Live progress** — speed, queue, pause / back

#### USB guide

After connecting the camera, pick files on the phone and import. Files save to the configured folder and can also sync to the system gallery.

<img src="./photo/03-usb-guide.webp" alt="USB guide" width="360" />

#### Browse & select

Tick media in the file browser, then download the selection in one tap.

<img src="./photo/07-browser-select.webp" alt="Browse and select" width="360" />

#### Transfer in progress

The queue runs the current batch and shows the active file, speed, and free space.

<img src="./photo/08-transfer.webp" alt="Transfer in progress" width="360" />

---

### 📡 FTP receive

- **Phone as receiver** — shows IP, port, username, and password
- **Camera pushes** — same network, then send photos to the phone
- **Receive log** — running count and today’s list while active

#### FTP guide

Put the camera and phone on the same network, then enter the parameters PixGo shows into the camera.

<img src="./photo/04-ftp-guide.webp" alt="FTP guide" width="360" />

#### FTP receive screen

Configure the camera from the **currently displayed** values. Passwords are protected by Android Keystore.

<img src="./photo/11-ftp-receive.webp" alt="FTP receive" width="360" />

Use only on trusted local networks.

---

### 🖼️ History & preview

- **Timeline / grid** — review imports by day
- **Detail preview** — rotate, rate, info, delete, and other light actions
- **Local paths** — history points at real saved files

<img src="./photo/09-history.webp" alt="Transfer history" width="360" />

<img src="./photo/10-viewer.webp" alt="Photo viewer" width="360" />

<img src="./photo/12-viewer-detail.webp" alt="Photo detail" width="360" />

---

### ⚙️ Settings & about

- **Connection modes** — whether home shows USB / FTP entries
- **Transfer behavior** — auto connect, incremental import, gallery sync, save folder
- **Preview & device** — keep screen on and related runtime options
- **About** — version and project blurb

#### Settings

The save folder is the primary destination. “Auto sync to gallery” only publishes to the system gallery; the two settings are independent.

<img src="./photo/05-settings.webp" alt="Settings" width="360" />

#### About PixGo

The live version is `versionName` in `app/build.gradle.kts` (currently **1.0.1**).

<img src="./photo/06-about.webp" alt="About" width="360" />

---

## 🧾 Release notes

Full technical changelog: [CHANGELOG.md](CHANGELOG.md). Highlights only below.

### V1.0.1 (2026-08-10)

- Fix FTP files landing in private app storage when “sync to gallery” is off
- Fix transfer history “Clear” resurrecting entries from disk scans
- Fix blank screen after rapid back-to-home from history
- Fix completed FTP photos missing from history due to MediaStore path normalization
- Add Share on local / history full-screen viewer

### V1.0.0 (2026-07-27)

- First stable release: USB import, FTP receive, transfer history, settings & security baseline
- Sony / DJI thumbnail & transfer performance; backup & integrity hardening

---

## 📥 Quick start

### Requirements

| Item | Requirement |
|------|-------------|
| OS | Android 10+ (API 29), 13+ recommended |
| Device | Phone / tablet with USB OTG |
| Space | ≥100MB free recommended |
| Network | Only for FTP receive; USB import can be offline |

### Install

1. **Download** the latest `PixGo-vX.X.X.apk` from [GitHub Releases](https://github.com/guliacer/PixGo/releases) (optional `checksums.txt`)
2. **Install** after allowing unknown sources
3. **Grant permissions** for media access, notifications, and so on  
   (see [Home & onboarding](#-home--onboarding))
4. **Start importing**
   - USB: connect camera → browse → download selection  
     (see [USB import](#-usb-import))
   - FTP: start receive → enter on-screen params on the camera → push photos  
     (see [FTP receive](#-ftp-receive))

### USB summary

1. Connect the camera with a data / OTG cable; set the camera to **PC Remote / MTP / PTP** (not charge-only)
2. Allow USB access when the phone prompts
3. In PixGo, open the camera browser → select files → transfer

### FTP summary

1. Open **FTP receive** in the app and start it
2. Configure the camera with the **IP, port, username, and password currently shown**  
   (passwords are Keystore-protected; do not use fixed weak credentials from old docs)
3. Push photos once camera and phone share a network

---

## ❓ FAQ

<details>
<summary><b>Where are files saved? How is that different from “auto sync to gallery”?</b></summary>

**A:** After transfer, files always land in the configured **save folder**.  
“Auto sync to gallery” is an optional extra step that publishes to the system gallery (MediaStore / DCIM, etc.).  
They are independent — with gallery sync off, files still stay in the save folder and appear in transfer history.

</details>

<details>
<summary><b>What is the FTP password? Can I use a fixed password from old docs?</b></summary>

**A:** Use the credentials currently shown on the FTP receive screen. Custom passwords are stored via Android Keystore.  
Do not reuse fixed weak passwords from old docs or third-party reposts.

</details>

<details>
<summary><b>USB is connected but no camera is found?</b></summary>

**A:** Check:
1. The phone supports OTG and has granted USB access
2. The camera USB mode is not charge-only
3. The cable carries data (some charge-only cables do not)
4. Tap USB connect on the PixGo home screen and scan again

</details>

<details>
<summary><b>FTP push fails?</b></summary>

**A:** Confirm camera and phone are on the same LAN or hotspot.  
Then match IP / port / username / password exactly with the on-screen values.  
Trusted local networks only.

</details>

<details>
<summary><b>History shows no photos?</b></summary>

**A:** History reads local files for completed tasks.  
Confirm the save folder is writable, then open history after transfers finish.  
If you just changed the save folder, new transfers go there; old records still point at old paths.

</details>

<details>
<summary><b>Which cameras are supported?</b></summary>

**A:** USB covers common MTP / Mass Storage devices (Sony / Canon / Nikon / DJI, etc.).  
FTP depends on whether the camera can push to a phone FTP server. Validate on real hardware.

</details>

---

## 🏗️ Architecture & stack

Clean Architecture + MVVM · Jetpack Compose · Hilt · Coroutines · Room

| Area | Tech | Version |
|------|------|---------|
| Language | Kotlin | 2.1.20 |
| UI | Compose BOM | 2025.05.01 |
| DI | Hilt | 2.55 |
| DB | Room | 2.7.0 |
| USB | libaums | 0.10.0 |
| FTP | Apache FTP Server | 1.2.0 |
| SDK | compile/target 36 · min 29 | |

Catalog: [gradle/libs.versions.toml](gradle/libs.versions.toml)

Version source of truth: `app/build.gradle.kts`

---

## 🔒 Security

- Treat on-screen FTP parameters as authoritative; custom passwords use Keystore
- Report vulnerabilities privately via [Security Advisories](https://github.com/guliacer/PixGo/security/advisories), not public Issues

---

## 🙏 Credits

Community & development support: l0veyou, Joverna, 君の公益, Any Router, 辛佬/Nexus Studio, DC community, Sharedchat  

Open source: libaums, Apache FTP Server, Jetpack Compose; theme inspiration from komi-store

---

## 📄 License & contact

[Apache License 2.0](LICENSE)

- Issues / Discussions: [github.com/guliacer/PixGo](https://github.com/guliacer/PixGo)
- Email: guliacer556@gmail.com
- WeChat: 1504481883 (urgent)

Last updated: 2026-08-10
