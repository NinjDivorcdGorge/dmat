# dMAT Prep

An independent Android study app for the Digital Master Test, inspired by Duolingo.

[Download signed APK](./dmat-prep.apk?raw=true) · [Setup guide](docs/SETUP.md)

## Features

- Separate lesson paths for Figure Sequences, Latin Squares, Math Equations, and General, with revision checkpoints, saved lessons, and section jumps.
- Offline Core practice with procedurally generated questions, adaptive difficulty, and worked explanations.
- 50 offline dMAT booklet questions and worked examples.
- Optional AI-generated General questions and study chat with attachments and saved Gemini, OpenRouter, or NVIDIA NIM models.
- Timed Draft exams with official PDF questions, a question navigator, automatic section submission, and per-question review.
- Answer combos, XP, levels, streaks, streak freezes, and accuracy and study-time stats.
- Home-screen widgets for study progress and quick access to chat, plus practice reminders and weekly summaries.
- Light, dark, and pitch black themes, reduced motion, and separate sound and haptic controls.

## Screenshots

<img src="docs/screenshots/practice.png" width="240" alt="Figure Sequences lesson path"> <img src="docs/screenshots/pdf-bank.png" width="240" alt="Bundled dMAT PDF bank"> <img src="docs/screenshots/draft.png" width="240" alt="Timed Latin Squares section in Draft with the pitch black theme">

## Build it yourself

1. Clone or download this repository. Open it in Android Studio and install **Android SDK Platform 37** and **Android SDK Platform-Tools** through SDK Manager.
2. Download the **2 September 2026 General Academic Module booklet** and save it as `app/src/main/assets/dmat-prep.pdf` inside the project. Gradle verifies that it matches the question index before packaging it. [Official g.a.s.t. booklet](https://www.d-mat.de/wp-content/uploads/2026/09/260902_dMAT_General-Academic-Module_Preparatoy-Materials_EN.pdf)
3. Run the Gradle wrapper from the project root using the command for your platform. The first build downloads the Gradle distribution and dependencies. API keys are optional and can be entered on the device after installation.

**Windows**

```powershell
.\gradlew.bat :app:assembleDebug
```

**macOS or Linux**

```sh
sh ./gradlew :app:assembleDebug
```

The installable APK is `app/build/outputs/apk/debug/app-debug.apk`. Transfer it to your Android device and open it, or use `adb install -r app/build/outputs/apk/debug/app-debug.apk` with USB debugging enabled. For SDK setup, tests, and a release build, see the [detailed setup guide](docs/SETUP.md#build-from-source).
