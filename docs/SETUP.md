# Set up dMAT Prep

## Quick start on your phone

Core practice, the bundled PDF bank, and Draft work without a key. Choose one provider to unlock General lessons.

1. Open dMAT Prep and enter your name.
2. Choose Gemini, OpenRouter, or NVIDIA NIM and paste that provider's key. Tap **Find models**, select a model, then tap **Continue**. Use **Skip** to begin without a key.
3. To add or change a model key later, open the Settings button in the upper right and choose **AI models**. Use **Add model** to save another model and **Active model** to switch. For optional web search, open **Web grounding → Add search key** in the same panel after saving your model key.

Open **Study chat** from the Practice toolbar or add its widget from the Android launcher. Your conversation stays available when you switch models. Sending a message includes recent chat history in the request to the selected provider.

Open the section list on a lesson path to reach the **PDF bank**. It is also linked from the locked General screen.

Choose **Settings → Appearance → Pitch black** to use a black background in Practice and Draft.

Gradle and the app never read `.env`. [.env.example](../.env.example) is a blank template for local notes. Android Keystore protects keys entered on the device. Android backup and device-transfer rules exclude settings, keys, saved Drafts, and study history.

## Get API keys

| Provider | Where to get your key |
| --- | --- |
| Gemini | Sign in to Google AI Studio and choose **Create API key**. [Google AI Studio API keys](https://aistudio.google.com/apikey) |
| OpenRouter | Open **API keys** in your workspace, create a key, and copy it when it appears. [OpenRouter API keys](https://openrouter.ai/settings/keys) |
| NVIDIA NIM | Open a chat model in the NVIDIA API Catalog, choose **Get API Key** on the model page, and sign in to your NVIDIA account. [NVIDIA API Catalog](https://build.nvidia.com/explore/discover) |
| Tavily | Copy an API key from the Tavily dashboard for optional web grounding. [Tavily dashboard](https://app.tavily.com/) |
| SerpApi | Sign in to your SerpApi dashboard and copy your private API key for optional web grounding. [SerpApi API key](https://serpapi.com/manage-api-key) |

Web grounding uses one optional search key. dMAT Prep allows up to three requests per day from this install per search provider. Your provider accounts also apply their own usage limits. [Search behavior](AI.md#web-grounding)

## Build from source

Clone or download the repository and open its root in Android Studio. In SDK Manager, install **Android SDK Platform 37** and **Android SDK Platform-Tools**. Use Android Studio's bundled JDK or a JDK that supports Gradle 9.6.1. Set the SDK path in Android Studio or through `ANDROID_HOME`. The project targets Java 17 bytecode and supports Android 8.0 and newer.

Before building, download or locate the **2 September 2026 dMAT General Academic preparatory booklet** and save it as `app/src/main/assets/dmat-prep.pdf` in the repository. Git ignores the file. Gradle checks that it matches the bundled question index and packages it into the APK for use offline. [Official g.a.s.t. booklet](https://www.d-mat.de/wp-content/uploads/2026/09/260902_dMAT_General-Academic-Module_Preparatoy-Materials_EN.pdf)

Run the following from the project root on Windows.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

On macOS or Linux, use the shell wrapper.

```sh
sh ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The signed debug APK is written to `app/build/outputs/apk/debug/app-debug.apk` and uses `org.dmatprep.practice.debug`. To install it without USB debugging, transfer the APK to your phone and open it from the Files app. Allow installation from that app if Android prompts you.

Use **Run** in Android Studio with an emulator or a USB-debugging-enabled phone. To install the APK from a terminal, use the following command.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Run UI tests

Start an Android emulator with a fresh debug installation, then run the instrumentation suite. The tests exercise onboarding, course switching, Practice input, Draft review, and screen transitions with and without reduced motion. They create practice and Draft records in the debug installation.

```sh
sh ./gradlew :app:connectedDebugAndroidTest
```

On Windows, use `.\gradlew.bat :app:connectedDebugAndroidTest`. Results are in `app/build/reports/androidTests/connected/debug/`.

## Release signing

The release application ID is `org.dmatprep.practice`. Keep your release keystore and its credentials outside version control.

```sh
keytool -genkeypair -v -keystore dmat-release.jks -alias dmat-release -keyalg RSA -keysize 3072 -validity 10000
```

Create `release.properties` in the project root. Use forward slashes for Windows paths.

```properties
storeFile=C:/path/to/dmat-release.jks
storePassword=your-keystore-password
keyAlias=dmat-release
keyPassword=your-key-password
```

Run `sh ./gradlew :app:assembleRelease` to build an APK or `sh ./gradlew :app:bundleRelease` to build an Android App Bundle. Use `gradlew.bat` on Windows. Release artifacts are unsigned unless `release.properties` is configured. Keep the same key and application ID for subsequent updates to the same installation. Change the application ID when publishing an independent fork.

## Source layout

| Area | Responsibility |
| --- | --- |
| `domain/` | Procedural generators, answer checking, and Practice and Draft session models |
| `data/` | Room, difficulty adaptation, stats, settings, and PDF rendering |
| `ai/` | Provider keys, model discovery, schema validation, rate limits, caching, and usage tracking |
| `ui/` | Compose screens, Practice and Draft themes, and answer and reward feedback |
| `engagement/` | Local reminders, the study widget, and idle cache refill |

The runtime prompt and output schema are documented in [AI generation](AI.md).

## Bundled PDF

The signed APK includes the full dMAT booklet. The source checkout includes the booklet-derived question index and figure crops. The booklet and its text and figures are copyrighted by g.a.s.t. The MIT license covers the app's original code and assets. [Booklet imprint](https://www.d-mat.de/wp-content/uploads/2026/09/260902_dMAT_General-Academic-Module_Preparatoy-Materials_EN.pdf#page=2)

Draft uses 20 tasks per Core section and all 27 General Academic questions from the booklet. The section timers follow the app's full Draft format.

Regenerate the bank index with Python 3 and Poppler's `pdftotext`.

```sh
python tools/index_pdf.py /path/to/260902_dMAT_General-Academic-Module_Preparatoy-Materials_EN.pdf
```

## Check rendering at 60 Hz

On a Motorola Edge 50 Pro, choose **Settings → Display → Display refresh rate**. At 60 Hz, each frame has about 16.7 ms. The app follows Android's selected mode and draws PDF regions at the display width, requesting a sharper bitmap after a zoom gesture settles. [Motorola display settings](https://help.motorola.com/hc/7150/14/global/en-gb/T2003130100.html) · [Android frame timing](https://developer.android.com/codelabs/jetpack-compose-performance)

With USB debugging enabled, confirm the active mode in `adb shell dumpsys display`. To measure the debug build, reset Android's frame counters, use the course picker, practice a question, and pinch a PDF page. Then collect the frame statistics.

```sh
adb shell dumpsys gfxinfo org.dmatprep.practice.debug reset
adb shell dumpsys gfxinfo org.dmatprep.practice.debug framestats
```
