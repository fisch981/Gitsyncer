# GitSyncer

[Deutsch](#-deutsch) | [English](#-english) | [Screenshots](#-screenshots)

[![Release](https://img.shields.io/github/v/release/fisch981/Gitsyncer?style=flat-square)](https://github.com/fisch981/Gitsyncer/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0+-green.svg?style=flat-square)](https://android.com)

---

## 🇩🇪 Deutsch

**GitSyncer** (`de.fisch981.gitsyncer`) ist eine moderne, native Android-App zur nahtlosen Zwei-Wege-Synchronisation beliebiger lokaler Verzeichnisse (z. B. **Obsidian Vaults**, Markdown-Notizen oder Quellcode-Repositories) mit Git-Hostern wie **GitHub**, **GitLab** und **Gitea**. Zusätzlich bietet GitSyncer einen spezialisierten **Release-APK-Modus** zum direkten Beziehen, Überwachen und Installieren von Android-Apps aus GitHub Releases.

### ⚡ Funktionen

- **Release-APK-Modus:** Lädt optional statt des gesamten Git-Repositorys ausschließlich kompilierte `.apk`-Dateien aus dem neuesten GitHub Release herunter – inklusive Release-Browser, Direktinstallation (`FileProvider`) und Versionsanzeige in der Benachrichtigung.
- **Vollständige Git-Engine (Eclipse JGit):** Zwei-Wege-, Nur-Push- und Nur-Pull-Synchronisation inkl. Klonen, Shallow-Clone (`depth = 1`), Diff-Viewer, Merge-Konfliktlösung („Lokal behalten“ vs. „Remote behalten“), Hard-Reset und sauberer Übertragung lokaler Löschungen.
- **Ruhige Hintergrund-Synchronisation:** Synchronisiert alle aktiven Repositories automatisch per `WorkManager` oder Quick-Settings-Kachel. Mit aktivierter Option *„Nur bei Änderungen benachrichtigen“* bleiben unveränderte Repos und bereits aktuelle APKs still, während echte Änderungen, ausstehende APK-Updates und Konflikte gemeldet werden; temporäre Offline-/DNS-Ausfälle (z. B. im Energiesparmodus) werden still abgefangen.
- **GitHub-Integration & SSH-Schlüsselverwaltung:** Zentrales Personal Access Token (PAT), 1-Klick-Repository-Import (blendet bereits eingerichtete Repos automatisch aus) sowie integrierter SSH-Key-Generator (Ed25519 & RSA) und Key-Import.
- **Zweisprachig (Deutsch & Englisch) & Material 3:** Folgt standardmäßig der Systemsprache und lässt sich jederzeit in den Einstellungen zwischen Systemstandard, Deutsch und Englisch umschalten.

### 📥 Download & Installation

Die signierte Release-APK steht direkt über GitHub Releases bereit:

👉 **[Neueste Version herunterladen (GitHub Releases)](https://github.com/fisch981/Gitsyncer/releases/latest)**  
🔄 **Automatische Updates über [Obtainium](https://github.com/ImranR98/Obtainium):** `https://github.com/fisch981/Gitsyncer` als App-Quelle hinzufügen.

### 🛠️ Entwicklung & Build

#### Voraussetzungen
- Android SDK (API 35, Min SDK 26)
- JDK 17
- Gradle 8.9+

#### Build-Befehl
```bash
./gradlew assembleRelease
```
Die signierte APK wird unter `app/build/outputs/apk/release/Gitsyncer-release.apk` erzeugt.

---

## 🇬🇧 English

**GitSyncer** (`de.fisch981.gitsyncer`) is a modern, native Android app for seamless two-way synchronization of arbitrary local folders (such as **Obsidian Vaults**, Markdown notes, or source code repositories) with Git hosting services including **GitHub**, **GitLab**, and **Gitea**. In addition, GitSyncer provides a dedicated **Release APK mode** to directly download, track, and install Android apps from GitHub Releases.

### ⚡ Features

- **Release APK Mode:** Optionally downloads only compiled `.apk` assets from the latest GitHub Release instead of cloning the full Git repository — including a release browser, one-tap installation (`FileProvider`), and APK version display in notifications.
- **Full Git Engine (Eclipse JGit):** Two-Way, Push-Only, and Pull-Only sync supporting clone, shallow clone (`depth = 1`), visual diff viewer, merge conflict resolution ("Keep Local" vs. "Keep Remote"), hard reset, and proper propagation of local deletions.
- **Quiet Background Sync:** Automatically syncs all active repositories via `WorkManager` or the Android Quick Settings tile. With *Notify only on changes* enabled, unchanged repos and up-to-date APKs sync silently while real updates, pending APK installs, and conflicts are surfaced; transient offline/DNS errors (such as during Battery Saver) are handled quietly.
- **GitHub Integration & SSH Key Manager:** Central Personal Access Token (PAT), 1-tap repository import (automatically hiding already configured repos), and built-in SSH key generator (Ed25519 & RSA) plus key import.
- **Bilingual (English & German) & Material 3:** Follows the system language by default and can be switched anytime in Settings between System Default, English, and German.

### 📥 Download & Installation

The signed release APK is available directly from GitHub Releases:

👉 **[Download Latest Release (GitHub Releases)](https://github.com/fisch981/Gitsyncer/releases/latest)**  
🔄 **Automatic updates via [Obtainium](https://github.com/ImranR98/Obtainium):** Add `https://github.com/fisch981/Gitsyncer` as an app source.

### 🛠️ Development & Build

#### Requirements
- Android SDK (API 35, Min SDK 26)
- JDK 17
- Gradle 8.9+

#### Build Command
```bash
./gradlew assembleRelease
```
The signed APK is generated at `app/build/outputs/apk/release/Gitsyncer-release.apk`.

---

## 📸 Screenshots

| Dashboard | Einstellungen / Settings | Release-APKs & Details | SSH-Schlüssel / SSH Keys |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/01-dashboard.png" width="210" alt="Dashboard" /> | <img src="screenshots/02-settings.png" width="210" alt="Settings" /> | <img src="screenshots/03-repo-detail.png" width="210" alt="Release APKs & Details" /> | <img src="screenshots/04-ssh-keys.png" width="210" alt="SSH Keys" /> |
| Übersicht aktiver & pausierter Repos mit Sammel-Sync & `+`-Button<br>*Active & paused repositories with batch sync & `+` button* | Sprachauswahl, Änderungs-Benachrichtigungen & zentraler GitHub-Account<br>*Language switcher, change-only notifications & central GitHub account* | Heruntergeladene APKs direkt installieren & ältere Releases laden<br>*One-tap APK installation & browse available GitHub releases* | Ed25519/RSA-Schlüssel generieren, importieren & Public Key kopieren<br>*Generate or import Ed25519/RSA keys & copy public key* |

---

## 📄 Lizenz / License

Veröffentlicht unter der [MIT-Lizenz](LICENSE) · Copyright (c) 2026 [fisch981](https://github.com/fisch981)  
Licensed under the [MIT License](LICENSE) · Copyright (c) 2026 [fisch981](https://github.com/fisch981)
