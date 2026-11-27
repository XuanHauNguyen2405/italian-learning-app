# Italiano SRS

An Android vocabulary learning app for Vietnamese learners of Italian (targeting B1–B2), built with **Kotlin**, **Jetpack Compose**, **Material 3** (AMOLED dark theme), **Room**, and **OpenAI-compatible AI** (defaulting to Groq).

---

## Core Features

### 1. SM-2 Spaced Repetition (`SrsScheduler`)
- Implements an SM-2 scheduling algorithm in [`SrsScheduler.kt`](app/src/main/java/com/example/italianlearningapp/domain/SrsScheduler.kt) with 4 review ratings:
  - **Again** (`AGAIN`): resets repetitions and schedules a 10-minute re-review.
  - **Hard** (`HARD`): scales interval by `1.2x` (minimum 1 day) and lowers ease factor by `0.15` (floor `1.3`).
  - **Good** (`GOOD`): 1 day → 6 days → `interval * easeFactor`.
  - **Easy** (`EASY`): boosts interval (`1.3x` bonus, minimum 4 days on first review) and increases ease factor by `0.15`.
- Real-time interval previews are displayed on study rating buttons.

### 2. AI Flashcard Generation & Grammar Q&A (`GeminiService`)
- Uses an OpenAI-compatible `POST /chat/completions` client in [`GeminiService.kt`](app/src/main/java/com/example/italianlearningapp/data/remote/GeminiService.kt) (configured for **Groq**'s free tier by default):
  - **Default Base URL**: `https://api.groq.com/openai/v1/`
  - **Default Model ID**: `openai/gpt-oss-120b` (with `reasoning_effort = "low"` and `max_completion_tokens = 4096`)
- **Quick-Add AI Flashcard**: generates Vietnamese meaning, article (`il`, `la`, `l'`, etc.), part of speech, CEFR level, usage nuance notes, 2 bilingual Italian–Vietnamese example sentences, and full verb conjugation data when `part_of_speech == "verbo"` (`response_format: { "type": "json_object" }`).
- **Ask AI (`askAiAboutWord`)**: interactive grammar & usage Q&A during study sessions (prepositions, `essere` vs `avere`, combined pronouns, register, synonyms).
- Resilient response parser strips `<think>...</think>` blocks and Markdown code fences so it works across Groq, OpenRouter, and DeepSeek models.
- Offline fallback: words can also be added/edited manually via [`WordDetailSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/WordDetailSheet.kt) or seeded with 3 B1–B2 sample words (`rendersi`, `abitudine`, `magari`).

### 3. Italian Verb Conjugation Table (`ConjugationBottomSheet`)
- Interactive verb conjugation bottom sheet ([`ConjugationBottomSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/ConjugationBottomSheet.kt)) with verb group, auxiliary (`essere`/`avere`), past participle, irregular indicator, and 6 persons (`io`, `tu`, `lui/lei`, `noi`, `voi`, `loro`) split across two tabs:
  - **Basic**: *Presente*, *Passato Prossimo*, *Imperfetto*, *Futuro Semplice*
  - **Advanced**: *Futuro Anteriore*, *Condizionale Presente*, *Congiuntivo Presente*, *Congiuntivo Imperfetto*
- Tap any conjugated form to hear its Italian pronunciation.

### 4. Italian Text-to-Speech (`ItalianTtsManager`)
- Uses Android's native `TextToSpeech` with `Locale.ITALIAN` ([`ItalianTtsManager.kt`](app/src/main/java/com/example/italianlearningapp/util/ItalianTtsManager.kt)).
- Automatically prepends noun articles (`il`, `lo`, `la`, `l'`, etc.) and adjusts speech rate (`0.9f` for single words, `0.95f` for example sentences).

### 5. Actionable Review Notifications & Daily Reminders
- Three customizable daily reminder slots (default `08:30`, `13:00`, `21:00`) persisted via [`ReminderPreferences.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderPreferences.kt).
- Scheduled with `AlarmManager` (`setExactAndAllowWhileIdle` when permitted) + a 6-hour `WorkManager` periodic fallback ([`ReminderScheduler.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderScheduler.kt), [`ReminderFallbackWorker.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderFallbackWorker.kt)) and rescheduled automatically on device boot ([`BootCompletedReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/BootCompletedReceiver.kt)).
- Notifications include direct **"Đã nhớ"** (`GOOD`) and **"Ôn lại"** (`AGAIN`) action buttons handled in the background by [`ReviewActionReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReviewActionReceiver.kt).

---

## Tech Stack

- **Language**: Kotlin (`2.2.10`), Coroutines & Flow, Kotlinx Serialization (`1.9.0`)
- **UI**: Jetpack Compose (BOM `2026.02.01`), Material 3, pure AMOLED dark theme ([`Color.kt`](app/src/main/java/com/example/italianlearningapp/ui/theme/Color.kt), [`Theme.kt`](app/src/main/java/com/example/italianlearningapp/ui/theme/Theme.kt))
- **Local Persistence**: Room (`2.8.5`) with KSP ([`AppDatabase.kt`](app/src/main/java/com/example/italianlearningapp/data/local/AppDatabase.kt), [`WordDao.kt`](app/src/main/java/com/example/italianlearningapp/data/local/WordDao.kt))
- **Networking**: OkHttp (`5.5.1`)
- **Background Scheduling**: `AlarmManager`, `WorkManager` (`2.12.0`), `BroadcastReceiver`
- **Build & SDK**: AGP `9.5.3`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`, Java 11

---

## Setup Guide

### 1. Configure `AI_API_KEY` in `local.properties`
Create or open `local.properties` in the project root (ignored by `.gitignore` so your key is never committed to GitHub) and add your Groq or OpenAI-compatible API key:

```properties
AI_API_KEY=your_api_key_here
```

[`app/build.gradle.kts`](app/build.gradle.kts) reads `AI_API_KEY` from `local.properties` at build time and exposes it via `BuildConfig.AI_API_KEY` (defaulting to `""` if omitted).

### 2. Changing the Endpoint or `MODEL_ID`
To switch models or providers (e.g., another Groq model, OpenRouter, or DeepSeek), update `BASE_URL` and `MODEL_ID` in [`GeminiService.kt`](app/src/main/java/com/example/italianlearningapp/data/remote/GeminiService.kt):

```kotlin
companion object {
    const val BASE_URL = "https://api.groq.com/openai/v1/"
    const val MODEL_ID = "openai/gpt-oss-120b"
    ...
}
```

### 3. Samsung One UI Battery Restriction (Recommended for Reliable Reminders)
On Samsung devices (One UI), aggressive background power saving can delay `AlarmManager` and `WorkManager` reminders:
1. Open the app and tap **Settings** (gear icon).
2. Grant **Notification permission** (`POST_NOTIFICATIONS`) and enable **Exact Alarms** (`SCHEDULE_EXACT_ALARM`).
3. Tap **"Tắt giới hạn pin Samsung (One UI)"** (or go to Android **Settings → Apps → Italian Learning App → Battery**) and select **Unrestricted** (*Không bị hạn chế*).

---

## Build & Run

### Command Line
```bash
# Build debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew testDebugUnitTest
```

The generated APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.

### Android Studio
1. Open the project in Android Studio.
2. Ensure `local.properties` contains your `sdk.dir` and `AI_API_KEY`.
3. Select an Android Emulator or physical device (API 24+) and click **Run (`Shift+F10`)**.
