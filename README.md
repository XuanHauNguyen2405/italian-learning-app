# Italian SRS (v1.4.5)

[![Android CI](https://github.com/XuanHauNguyen2405/italian-learning-app/actions/workflows/android-ci.yml/badge.svg)](https://github.com/XuanHauNguyen2405/italian-learning-app/actions/workflows/android-ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

An Android Italian vocabulary learning app for Vietnamese learners (targeting B1–B2), built with **Kotlin**, **Jetpack Compose**, **Material 3** (warm MochiMochi-inspired Light & Soft Dark themes), **FSRS-6** spaced repetition, **Room** (non-destructive migrations up to v10), **Wiktionary REST API**, and **OpenAI-compatible AI** (BYOK with Groq's free tier).

## What's New in v1.4.5
- **One-Tap Continuous Batched EN-Gloss Backfill (`EnglishBackfillRunner`, `AiDictionaryService`, `WordDao`, `HomeViewModel`, `AiConfigSection`):** Replaces the old 10-word-per-tap backfill cap with a continuous, resumable multi-word JSON-array runner that processes **all** remaining words missing `englishMeaning` in a single tap (`10` words per request, `1.2s` inter-chunk pacing):
  - **Resilient Rate-Limit & Error Recovery:** Parses `HTTP 429` `Retry-After` headers (clamped `2–60s`) or applies exponential backoff (`2s → 4s → 8s → 16s`) with live 1-second countdown status; retries transient/parse errors and falls back to a single-level chunk split (`5 + 5`) so one problematic entry cannot block the batch; halts immediately on `401`/`403` auth errors while keeping all previously saved chunks intact.
  - **Safe Per-Batch Persistence & Isolation:** Writes only `words.englishMeaning` immediately after each chunk (`updateEnglishMeaningsBatch`)—never modifying `meaningVi`, `sensesJson`, `SrsProgressEntity`, `review_logs`, or `word_facets`. Room DB remains unchanged at schema version **`10`**.
  - **Live Settings Progress & Controls:** Shows remaining missing count, chunk badge (`Lô X/Y`), live progress bar, auto-save reassurance note, temporary `keepScreenOn` while actively running, cooperative **`Tạm dừng / Dừng`** button, and a **`Thử lại N từ lỗi`** button when any entries fail.
- **Word-Creation Audit (`SampleData`):** Audited all word-creation paths (`WordRepository.addWordWithAi`, `previewReEnrichWordWithAi`, `WordDetailSheet`, `BackupManager`, `SampleData`) and populated `englishMeaning` for the seeded B1–B2 sample words (`rendersi`, `abitudine`, `magari`).

## Highlights from v1.4.4
- **Split Daily Limits — New Words/Day vs. Unlimited Due Reviews (`ReminderPreferences`, `DailyReviewQueueSelector`, `StudyViewModel`, `HomeViewModel`, `DashboardScreen`, `StudyAppearanceSection`):** Replaces the old single combined daily cap with separate tracks matching MochiMochi/FSRS best practice:
  - **Daily New-Word Limit (`Số từ mới mỗi ngày`):** Configurable presets (`0 — Tạm dừng`, `5`, `10` default, `15`, `20`, `30`, `Không giới hạn`) with date-aware rollover tracking (`dailyIntroducedNewWordIds` + temporary `dailyBonusNewWords`), session order selector (`Ôn từ cũ trước` default, `Xen kẽ`, `Từ mới trước`), and a one-time automatic migration (`splitLimitsMigrated`).
  - **Unlimited Due Reviews by Default:** Moves the legacy review cap under an expandable **`Tùy chọn nâng cao`** setting defaulting to `0` (`Không giới hạn` — recommended for FSRS-6).
  - **Three-Bucket Queue & Two-Track Dashboard:** Cleanly splits cards into `rescueWords` (exempt from quotas), `dueReviewWords`, and `availableNewWords`. Adds dedicated `StudyLaunchMode` (`COMBINED`, `REVIEWS_ONLY`, `NEW_ONLY`), 2-track dashboard cards (**`Ôn tập đến hạn`** and **`Từ mới hôm nay`** with **`+ Học thêm 5 từ`**), and full Atomic Undo rollback. Quick Practice, Audio Review, and Primer remain quota-exempt.
  - **Quota-Safe Background Reminders (`SrsNotificationCoordinator`, `ReviewNotificationHelper`):** Reaching the daily new-word limit never suppresses due `REVIEW` / `LEARNING` / `RELEARNING` alerts; unseen `NEW` words never trigger standalone notifications; morning due-review alerts (07:00–11:59) optionally fold in a concise `"Còn X từ mới hôm nay"` hint.
  - **Backup Compatibility:** `BackupModels` / `BackupManager` round-trip `dailyNewWordLimit` and `studySessionOrder` (optional nullable fields for backward compatibility). Room DB stays unchanged at schema version **`10`**.
- **Compose & R8 Performance Optimization Pass:**
  - **Offloaded ViewModel Computation & Batched Facet Queries (`HomeViewModel`, `StudyViewModel`, `WordRepository`):** Moves Notebook derivations off the main thread onto `Dispatchers.Default` with `150ms` search debouncing and precomputed flat `NotebookWordUiModel`; eliminates Room N+1 facet queries in `StudyViewModel.startSession()` via `getAllFacetsOnce()`.
  - **Lower Recomposition & Smoother Animations (`HomeScreen`, `DashboardScreen`, `StudyScreen`, `StudyFeedbackBanner`, `StudyTopBar`, `ExerciseComponents`, `ConjugationBottomSheet`):** Replaces static filter `LazyRow` with scrollable `Row`, adds `LazyColumn` `contentType` keys, defers bar-chart height scaling and card drag/tilt/stamp animations to `graphicsLayer`, tightens card flips to `240ms` (`derivedStateOf` for front/back & swipe stamps), isolates `TextFieldValue` state inside leaf typing inputs so typing does not recompose the parent exercise card, adds subtle haptic feedback, and expands Study top bar close/undo touch targets to `>= 48dp`.
  - **R8 Full-Mode Serialization Keep Rules (`app/proguard-rules.pro`):** Adds explicit keep rules for `data.backup.**$$serializer`, `Companion`, and `KSerializer serializer(...)` under AGP `9.5.3` R8 full mode.

## Highlights from v1.4.3
- **Brand Refresh — `Italian SRS`:** Rebranded all user-facing labels, launcher name (`app_name`), onboarding/dashboard copy, notification titles, Wiktionary `User-Agent`, ProGuard header, and documentation from `Italiano SRS` to **`Italian SRS`**.
- **APK & Backup Naming (Backward Compatible):** Switched release/debug APK archive prefix to `ItalianSRS-v<version>` (e.g., `ItalianSRS-v1.4.3-release.apk`) and default SAF backup filenames to `italian-srs-backup-YYYY-MM-DD.json`. New exports write `format: "italian_srs_backup"`, while imports continue accepting both `"italian_srs_backup"` and legacy `"italiano_srs_backup"` (`v1.4.2`) seamlessly.
- **Safe In-Place Upgrades Preserved:** Unchanged `applicationId`, Kotlin `namespace`/packages, Room DB name & schema version **`10`**, `SharedPreferences`/Keystore aliases, notification channel IDs, release keystore, and empty release `BuildConfig.AI_API_KEY`.

## Highlights from v1.4.2
- **Full JSON Backup & Restore via Android SAF (`BackupModels`, `BackupSerializer`, `BackupManager`, `SettingsViewModel`, `BackupRestoreSection`):** Export and restore your entire learning history offline using Android's Storage Access Framework (`CreateDocument` / `OpenDocument` — zero extra storage permissions required). Exports include `words` (with EN glosses, senses, examples, preposition guides, gender forms), FSRS-6 `srs_progress`, `verb_conjugations`, `review_logs`, `word_facets`, and optional study preferences inside a versioned, platform-agnostic JSON envelope (`format: "italian_srs_backup"`, accepting legacy `"italiano_srs_backup"` on import, `backupVersion: 1`, `dbSchemaVersion: 10`) ready for future cross-platform iOS import.
- **Safe `Merge` vs. Atomic `Replace All` Restore (`BackupManager`):** Both modes run inside a single atomic Room `withTransaction` so corrupt files or errors never leave partial state behind. **`Merge` (default safe mode)** matches existing entries by normalized article-stripped Italian headword (`WordRepository.normalizeItalianWordKey`), remaps all child foreign keys (`oldWordId → newWordId`) to prevent ID collisions, backfills only blank metadata (preserving richer local entries), keeps newer FSRS-6 `lastReviewedAt` progress (tie-breaking on review count/repetitions), deduplicates `review_logs` by `(wordId, reviewedAt, rating)`, and merges `word_facets` conservatively. **`Replace All`** requires a second confirmation dialog and atomically replaces all tables in FK-safe order before reconciling `SrsNotificationCoordinator`.
- **Strict Security Allowlist & Validation (`BackupSerializer`, `BackupManager`):** Backup export and import strictly exclude API keys, Android Keystore ciphertext, `lastAlertedCardIds`, internal alarm IDs, and `lastBackupAtMillis`—restoring a backup never overwrites your device's saved AI key. Imports enforce a `25 MB` bounded stream limit, validate `format`, reject newer `dbSchemaVersion > 10` with a clear update prompt, validate required word fields, and handle omitted optional fields gracefully for backward compatibility. Room stays at schema version **`10`**.

## Highlights from v1.4.1
- **Tuned Spacing & Retrievability-Driven Adaptive Notifications (`SrsScheduler`, `ReminderPreferences`, `SrsNotificationCoordinator`):** Lowers default `desiredRetention` to `0.88` with expanded quick-pick presets (`85%`, `88%`, `90%`, `92%`, `95%`) and a concise spacing-impact note; enforces a `>= 1 day` (`24h`) floor for `NEW/LEARNING → HARD`; makes Rescue Batch delay configurable (`15 / 30 / 45 / 60 min`, default `45 min`); removes any fixed daily notification cap while adding 18-minute smart batching, fragile-card near-term priority, 2-hour mature-card folding, and retrievability-drop (`>= 2.5%`) unanswered-alert backoff.
- **EN-Anchored AI Dictionary & L3 English Glosses (`AiDictionaryService`, `WordEntity`, `StudyAppearanceSection`, `AiConfigSection`):** Anchors AI generation with Wiktionary grounding, EN-first JSON (`english_meaning`, per-sense `english_meaning`, `false_friend_note`), and low temperature (`0.15`); adds a persisted **`Hiện dòng nghĩa tiếng Anh (L3)`** toggle (default ON) revealed strictly after answering/flipping, a manual **`Rà soát lại nghĩa bằng AI`** flow with optional context note and compact diff preview (preserving SRS/logs/facets), and resumable legacy EN-gloss backfill in **Settings**.
- **Post-Answer Examples in Multiple Choice (`ExerciseComponents`):** Reveals a contextual example card strictly after selecting an option, showing the paired Italian sentence (target word highlighted + TTS replay button), Vietnamese translation, and optional muted `EN:` gloss line.
- **Multi-Faceted Word Mastery — "Nhớ hẳn" (`WordFacetEntity`, `MasteryEvaluator`, `ExerciseEngine`, `WordDetailSheet`, `HomeScreen`, `DashboardScreen`):** Introduces a non-destructive Room **`v9 → v10`** migration adding `words.englishMeaning` and the `word_facets` table (exported schema [`10.json`](app/schemas/com.example.italianlearningapp.data.local.AppDatabase/10.json)). Dynamically computes required skill facets (`MEANING`, up to 4 `SENSE_i`, `ARTICLE_GENDER`, `CLOZE_CONTEXT`, up to 3 core `CONJ_<tense>`, and `PREPOSITION`), caps mature SRS cards with missing facets honestly at Level 4 (**`Gần thuộc — còn thiếu kỹ năng`**), promotes to Level 5 (**`Nhớ hẳn`**) only once every required facet passes, targets unmastered facets in `MIXED` sessions, supports Atomic Undo rollback, and surfaces compact fraction badges (`3/5`) and facet checklists across the Notebook and Word Detail sheet.

## Highlights from v1.4.0 (Step 5/5 — Learning-Science Roadmap Complete)
- **Hands-Free Pimsleur-Style Audio Review (`AudioReviewSpeaker`, `AudioReviewViewModel`, `AudioReviewScreen`, `AudioReviewControls`):** Launches directly from the Home Dashboard (**`🎧 Nghe – Nhẩm rảnh tay`**) using 100% offline Android TTS (`vi-VN` + `it-IT`) with proper `AudioManager` focus handling (auto-pausing cleanly on incoming calls or competing media), wake-screen preservation only while actively playing, and a timeout-guarded coroutine bridge so stalled TTS engines can never hang the session.
- **Configurable Automated Recall Loop & Atomic Sense Integration (`AudioReviewViewModel`, `ReminderPreferences`, `AtomicSenseSelector`):** Supports 3 deck sources (**`Từ cần củng cố`** prioritizing rescue/leech/low-retrievability cards, **`Đến hạn hôm nay`**, and **`Ngẫu nhiên`**), persisted direction (`Việt → Ý` active spoken production or `Ý → Việt` listening comprehension), configurable think pause (`3s / 4s / 5s / 7s`), speech rate (`0.75x / 0.9x / 1.0x`), optional Italian example playback, and in-session **`Nhắc lại cuối phiên`** re-queuing. Reuses `AtomicSenseSelector` so every spoken card drills one focused Vietnamese meaning paired 1-to-1 with its matching Italian example, and degrades gracefully with visual prompts + a dismissible setup notice when `vi-VN` voice data is not installed on the device.
- **Strict SRS Isolation & 5-Step Learning-Science Roadmap Completed (`v1.3.2`–`v1.4.0`):** Audio Review runs purely as a hands-free reinforcement loop—leaving `SrsProgressEntity`, `dailyReviewedWordIds`, and `review_logs` completely untouched (Room DB remains at v9). Together with `v1.3.2` (`review_logs` & True Retention analytics), `v1.3.3` (offline Verb Conjugation & Preposition drills), `v1.3.4` (New-Word Quick Check & Active Error Correction with diff highlighting), and `v1.3.5` (Atomic Sense Prompts), `v1.4.0` completes the 5-step evidence-based learning-science upgrade.

## Highlights from v1.3.5 (Step 4/5)
- **Atomic Sense Prompts for Polysemous Words (`AtomicSenseSelector`, `ExerciseEngine`, `StudyViewModel`):** Reduces working-memory overload by drilling multi-meaning Italian words (e.g., *piano*, *tempo*, *prendere*, *correre*) one distinct sense per review turn, deterministically rotating across every stored sense (`sensesJson`) as review counts advance while falling back gracefully to legacy single-meaning entries without clutter (`Nghĩa 1/1` badges are never shown).
- **1-to-1 Meaning/Example Alignment & Multiple-Choice Ambiguity Guard (`ExerciseEngine`, `AtomicSenseSelector`):** Pairs every `ClozeTyping` prompt's focused Vietnamese meaning (`targetMeaningVietnamese`) strictly 1-to-1 with that exact sense's masked example sentence (never mixing Sense A's meaning with Sense B's example), and prevents `MultipleChoice` distractors from overlapping with any primary or secondary sense of the target word.
- **Focused Flashcards, Collapsible Secondary Senses & Settings Toggle (`FlashcardComponents`, `ExerciseComponents`, `StudyAppearanceSection`, `ReminderPreferences`):** Displays a non-spoiling **`Nghĩa X/Y • POS/Context`** badge on Flashcard Front and Active Recall prompts, highlights only the targeted sense + paired example on Flashcard Back, tucks remaining meanings behind a collapsed-by-default **`Xem thêm N nghĩa khác`** pill on both Flashcard Back and post-answer feedback, and adds a persisted **"Tách riêng từng nghĩa (từ đa nghĩa)"** toggle (default ON) under **Settings**—with zero Room schema changes (DB stays at v9) and full FSRS-6 / `review_logs` / Atomic Undo compatibility.

## Highlights from v1.3.4 (Step 3/5)
- **Active Error Correction with Character-Level Diff Highlighting (`TypingDiffHelper`, `StudyViewModel`, `StudyFeedbackBanner`, `ExerciseComponents`):** Whenever a typing exercise (`ClozeTyping`, `DirectTyping`, `CONJUGATION_TYPING`, `GenderReflex`, or typing-mode `PREPOSITION_FILL`) is answered incorrectly, displays a crisp visual diff comparing **`Bạn gõ:`** (striking wrong/extra characters and flagging accent mismatches) against **`Đáp án đúng:`** (highlighting missing/corrected characters with instant TTS replay), and optionally gates the 4 FSRS rating buttons behind a focused inline re-typing input (**"Gõ lại đáp án đúng để chốt trí nhớ:"** + `ItalianAccentBar` + **`Bỏ qua lần này`** escape hatch). Exact matches and accent-only warnings skip forced correction seamlessly, and learners can toggle **"Gõ lại đáp án đúng khi sai"** (default ON) under **Settings** ([`StudyAppearanceSection.kt`](app/src/main/java/com/example/italianlearningapp/ui/settings/StudyAppearanceSection.kt), [`ReminderPreferences.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderPreferences.kt)).
- **New-Word Quick Check — Early Retrieval Primer (`HomeViewModel`, `HomeScreen`, `ExerciseEngine`, `StudyViewModel`, `StudyScreen`):** Tracks newly created words added during the current session (via AI Quick-Add, related-word queue, or manual entry) in an in-memory `StateFlow` and displays a compact, dismissible **`⚡ Chốt nhanh N từ vừa thêm`** banner at the top of the Notebook (`Sổ từ`) tab. Tapping **`Kiểm tra ngay`** launches a lightweight, practice-only primer round scoped strictly to those new words—using approachable Multiple Choice & hinted Direct Typing with automatic Italian TTS playback—while leaving `SrsProgressEntity`, `dailyReviewedWordIds`, `review_logs`, and streaks 100% untouched.

## Highlights from v1.3.3 (Step 2/5)
- **Offline Verb Conjugation Drills (`CONJUGATION_TYPING`):** Uses existing Room `VerbConjugationEntity` data to deterministically drill real verb tenses (*Presente* and *Passato prossimo* at lower SRS levels, mixing *Imperfetto*, *Futuro semplice*, and *Condizionale* at higher levels) across subject pronouns (`io`–`loro`), with gendered compound grading (`sono andato` / `sono andata` / `sono andato/a`), forgiving accent warnings, and a post-answer tense mini-table + auxiliary summary.
- **Offline Preposition Reflex & Typing Drills (`PREPOSITION_FILL`):** Uses existing Room `preposition_guide` data to mask simple (`a`, `di`, `da`, `in`, `con`, `su`, `per`, `tra`, `fra`) and articulated (`al`, `alla`, `all'`, `dell'`, `nella`, etc.) prepositions with word-boundary / elision-aware matching, 4 distinct style-matched preposition chips in `MIXED` mode (or typing input in `TYPING_ONLY`), and post-answer grammar rule callouts.
- **Grammar-Aware Study Rotation & Retention Analytics (`ExerciseEngine`, `ExerciseComponents`, `RetentionAnalytics`, `RetentionStatsSheet`):** Interleaves `CONJUGATION_TYPING` and `PREPOSITION_FILL` cleanly into `StudyMode.MIXED` and `StudyMode.TYPING_ONLY` (keeping `FLASHCARD_ONLY` unchanged and falling back safely for nouns without grammar data), logs both new exercise types into `review_logs` with Atomic Undo consistency, and displays **`Chia động từ`** and **`Giới từ`** accuracy rows inside [`RetentionStatsSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/RetentionStatsSheet.kt).

## Highlights from v1.3.2 (Step 1/5)
- **Persistent Review Logs & Non-Destructive Room `v8 → v9` Migration (`ReviewLogEntity`, `ReviewLogDao`, `AppDatabase`):** Records every normal SRS review (including rating, `previousState`/`newState`, `elapsedDays`, `scheduledDays`, post-review stability & difficulty, and `exerciseType`) into a dedicated `review_logs` table with `ON DELETE CASCADE` integrity and exported Room schema [`9.json`](app/schemas/com.example.italianlearningapp.data.local.AppDatabase/9.json).
- **FSRS True Retention & Exercise Accuracy Analytics (`RetentionAnalytics`):** Pure offline analytics engine computing standard FSRS True Retention (strictly on `previousState == REVIEW` logs with `HARD`/`GOOD`/`EASY` as pass and `AGAIN` as fail, requiring at least 5 samples) across **7-day**, **30-day**, and **All-time** windows, comparing results against your configured FSRS `desiredRetention`, breaking down accuracy per Active Recall exercise type, and building a 7-day daily review volume histogram.
- **Dashboard Retention Summary Card & Analytics Sheet (`DashboardScreen`, `RetentionStatsSheet`, `HomeViewModel`):** Adds a compact, tappable **`Hiệu quả ghi nhớ (True Retention)`** card on the Home dashboard completely decoupled from 1-second countdown tickers, opening a rich bottom sheet with 7d/30d/All-time comparison cards, personalized target insights, a 7-day activity strip, and weakest-first exercise accuracy bars.
- **Atomic Undo Log Rollback & Quick Practice Isolation (`WordRepository`, `StudyViewModel`):** Captures the exact inserted `reviewLogId` on every normal SRS review so tapping **Undo** atomically deletes that exact `review_logs` row alongside rolling back FSRS progress, streak, daily quota, and rescue state—while Quick Practice (`isPracticeOnly = true`) remains 100% excluded from `review_logs`.

## Highlights from v1.3.1
- **Unified Session-End Rescue Batching (`StudyViewModel`, `WordRepository`):** Tracks all words rated `AGAIN` that remain in `LEARNING`/`RELEARNING` during a study session and aligns them at session end (or exit/pause) to ONE unified near-term batch timestamp (`sessionEnd + 15 minutes`), preventing staggered notification pings.
- **Dedicated Daily-Quota-Exempt Rescue Lane (`DailyReviewQueueSelector`, `HomeViewModel`, `StudyViewModel`):** Separates `LEARNING`/`RELEARNING` forgotten words from regular `NEW`/`REVIEW` due words so forgotten words are never locked behind tomorrow's rollover, never inflate `dailyReviewedWordIds`, and never pollute tomorrow's deferred regular backlog (`deferredBacklogCount`).
- **Remembered Cohort Alignment (`SrsScheduler`):** Graduating a rescued or remembered word into `REVIEW` (`intervalDays >= 1`) aligns `nextReviewAt` to a unified daily morning review cohort (`08:00` or Quiet Hours end), merging recovered rescue words cleanly into the same 1-day cohort as words remembered during the main session.
- **Dashboard Rescue Action Card & Isolated Live Cooldown Banner (`DashboardScreen`):** Displays a high-visibility warm coral/amber **`🔥 Ôn lại N từ vừa quên`** card when rescue words are due—or a compact **`⏳ N từ vừa quên sẽ nhắc sau mm:ss`** banner with an isolated 1-second ticker and an instant **`Ôn luôn ngay`** button—even when the daily goal card is active.
- **Rescue-Aware Notification Coordinator (`SrsNotificationCoordinator`, `ReviewNotificationHelper`, `ReminderAlarmReceiver`):** Prioritizes unified Rescue Batch countdowns and due alerts ahead of daily-quota exhaustion while strictly obeying Quiet Hours, then suppresses chimes cleanly until tomorrow once all rescue words graduate.

## Highlights from v1.3.0
- **FSRS-6 Spaced Repetition Engine (`SrsScheduler`):** Upgraded from heuristic SM-2 to a pure Kotlin, 100% offline **FSRS-6** scheduler ([`SrsScheduler.kt`](app/src/main/java/com/example/italianlearningapp/domain/SrsScheduler.kt)) with all 21 default weights, power-law forgetting curve (`R(t, S)`), same-day short-term stability, and two-phase mobile learning/relearning steps.
- **Post-Lapse Stability Preservation:** Forgetting a mature review card no longer resets it back to a 1-day interval—it enters a 10-minute `RELEARNING` step and graduates back to `REVIEW` using FSRS-6's calibrated post-lapse stability.
- **Configurable Desired Retention (`85%` / `90%` / `92%` / `95%`):** Pick your target recall probability under **Settings → Mục tiêu tỷ lệ nhớ (FSRS-6)** ([`StudyAppearanceSection.kt`](app/src/main/java/com/example/italianlearningapp/ui/settings/StudyAppearanceSection.kt), [`ReminderPreferences.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderPreferences.kt)) to balance memory strength against daily review load.
- **Live 4-Button FSRS-6 Interval Previews, Leech Detection & Card Insights:** Every flashcard and Active Recall exercise displays live FSRS-6 intervals across all 4 buttons (`Quên`, `Khó`, `Tốt`, `Dễ`), flags persistently difficult cards with a subtle **`Từ khó nhớ`** badge, and surfaces Stability (`S`), Difficulty (`D/10`), and current Retrievability (`R%`) inside [`WordDetailSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/notebook/detail/WordDetailSheet.kt).
- **Retrievability-First Queue Ordering & Non-Destructive Room `v7 → v8` Migration:** [`DailyReviewQueueSelector.kt`](app/src/main/java/com/example/italianlearningapp/domain/DailyReviewQueueSelector.kt) prioritizes `LEARNING`/`RELEARNING` cards and lowest current retrievability first, while [`AppDatabase.kt`](app/src/main/java/com/example/italianlearningapp/data/local/AppDatabase.kt) migrates existing progress non-destructively into FSRS-6 fields (`fsrsStability`, `fsrsDifficulty`, `fsrsState`, `lapses`) with exported schema [`8.json`](app/schemas/com.example.italianlearningapp.data.local.AppDatabase/8.json).

## Highlights from v1.2.3
- **Configurable Daily Review Limit (Default 20/day):** Choose your daily cap (`10`, `15`, `20`, `30`, `50`, or `Không giới hạn`) in **Settings** ([`StudyAppearanceSection.kt`](app/src/main/java/com/example/italianlearningapp/ui/settings/StudyAppearanceSection.kt)) backed by date-aware persistence in [`ReminderPreferences.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderPreferences.kt) that auto-resets at local midnight.
- **Prioritized Due Queue Selection & Backlog Safety:** [`DailyReviewQueueSelector.kt`](app/src/main/java/com/example/italianlearningapp/domain/DailyReviewQueueSelector.kt) prioritizes due words most vulnerable to forgetting (shortest `intervalDays`, lowest repetitions, oldest `nextReviewAt`) while keeping deferred backlog words safely queued for tomorrow.
- **Calm Daily Goal Completion & `+10 Extra` Bonus:** Once the daily target is met, the Home Dashboard ([`DashboardScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/DashboardScreen.kt)) displays daily progress (`Hôm nay: X/Y từ`), switches to `"Bạn đã hoàn thành mục tiêu hôm nay!"` with a live rollover countdown (respecting Quiet Hours if enabled), and offers a temporary **`+ Ôn thêm 10 từ`** button alongside **`🎯 Luyện nhanh 5 câu`**.
- **Atomic Undo Quota Rollback & Notification Alignment:** Tracks unique reviewed word IDs per day (re-queued `AGAIN` cards never double-count; Quick Practice stays excluded), rolls back daily quota on Undo in [`StudyViewModel.kt`](app/src/main/java/com/example/italianlearningapp/ui/viewmodel/StudyViewModel.kt), and aligns [`SrsNotificationCoordinator.kt`](app/src/main/java/com/example/italianlearningapp/notification/SrsNotificationCoordinator.kt) to cap notification counts and suppress due chimes once the daily goal is reached.

## Highlights from v1.2.2
- **UI & Notification Architecture Modularization:** Split oversized Compose screens and notification logic into focused, single-responsibility modules under `ui/study/`, `ui/settings/`, `ui/notebook/detail/`, and `notification/` (`SrsNotificationCoordinator`, `ReviewNotificationRenderer`, `ReviewAlarmScheduler`) while preserving all existing UX behavior.
- **Provider-Neutral AI Service Naming:** Renamed `GeminiService` → [`AiDictionaryService`](app/src/main/java/com/example/italianlearningapp/data/remote/AiDictionaryService.kt) across source, ProGuard rules, tests, and documentation (keeping all `SharedPreferences` keys unchanged for seamless in-place upgrades).
- **Atomic Undo & Streak Consistency:** Undoing a review card in normal SRS mode now rolls back both `SrsProgressEntity` and any daily review/streak increment via a pre-review snapshot ([`StudyStreakPreferences.kt`](app/src/main/java/com/example/italianlearningapp/data/local/StudyStreakPreferences.kt), [`StudyViewModel.kt`](app/src/main/java/com/example/italianlearningapp/ui/viewmodel/StudyViewModel.kt)), while Quick Practice (`isPracticeOnly = true`) remains fully isolated.
- **Room Schema Export & Real SQLite Migration Verification:** Enabled `exportSchema = true` with KSP schema baseline committed at [`app/schemas/.../7.json`](app/schemas/com.example.italianlearningapp.data.local.AppDatabase/7.json) and added headless Robolectric SQLite integration tests ([`AppDatabaseRealMigrationTest.kt`](app/src/test/java/com/example/italianlearningapp/data/local/AppDatabaseRealMigrationTest.kt)) verifying full `v1` → `v7` data preservation across `words`, `srs_progress`, and `verb_conjugations`.
- **ViewModel Unit Test Suites, GitHub Actions CI & MIT License:** Added dedicated [`HomeViewModelTest.kt`](app/src/test/java/com/example/italianlearningapp/ui/viewmodel/HomeViewModelTest.kt) and [`StudyViewModelTest.kt`](app/src/test/java/com/example/italianlearningapp/ui/viewmodel/StudyViewModelTest.kt) suites, automated CI ([`.github/workflows/android-ci.yml`](.github/workflows/android-ci.yml)) running `testDebugUnitTest`, `assembleDebug`, and `lintDebug`, and added an [MIT License](LICENSE).

## Highlights from v1.2.1
- **Android Keystore BYOK Encryption & Backup Exclusion:** Encrypts user-supplied API keys at rest with **Android Keystore (`AES/GCM/NoPadding`)** (migrating legacy plaintext keys seamlessly on first read and recovering gracefully on keystore invalidation), explicitly excludes `italian_ai_config_prefs.xml` from Android Auto Backup ([`backup_rules.xml`](app/src/main/res/xml/backup_rules.xml)) and cloud/device transfer ([`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml)), and enforces `https://`-only AI Base URLs with sensitive token redaction.
- **Offline SRS vs. Online AI Privacy Boundary:** All vocabulary flashcards, spaced-repetition scheduling, and Active Recall exercises run **100% offline** in Room on-device; network requests are only made when you explicitly invoke online AI flashcard generation, enrichment, or grammar Q&A (sending the queried word/question to your configured HTTPS AI provider and Wiktionary REST API).
- **Serialized Notification & Alarm Synchronization:** Guards [`SrsNotificationCoordinator.kt`](app/src/main/java/com/example/italianlearningapp/notification/SrsNotificationCoordinator.kt) with a coroutine `Mutex` and coalescing serial runner so overlapping lifecycle, DB, and alarm triggers never interleave or overwrite newer exact alarms.
- **Strict AI Output Validation & Duplicate Vocabulary Guard:** Rejects blank/malformed AI JSON responses before persisting, filters incomplete examples/conjugations, and checks normalized headwords both **before** calling remote AI and again under a write mutex before Room insertion—preventing duplicate entries, wasted tokens, and accidental SRS resets.
- **Isolated 1-Second Dashboard Countdown:** Decouples the 1-second countdown ticker from full vocabulary aggregations in [`HomeViewModel.kt`](app/src/main/java/com/example/italianlearningapp/ui/viewmodel/HomeViewModel.kt) and scopes recomposition strictly to the countdown pill in [`DashboardScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/DashboardScreen.kt), while preserving instant `00:00` transitions to `"Ôn tập ngay!"`.

## Highlights from v1.2.0
- **Offline Active Recall Exercises (`Mixed` / `Flashcard Only` / `Typing Only`):** Interactive practice powered 100% offline by your existing Room vocabulary ([`ExerciseEngine.kt`](app/src/main/java/com/example/italianlearningapp/domain/practice/ExerciseEngine.kt), [`ExerciseComponents.kt`](app/src/main/java/com/example/italianlearningapp/ui/study/ExerciseComponents.kt), [`StudyScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/study/StudyScreen.kt)):
  - **Adaptive Mode Switcher:** Switch anytime between `Hỗn hợp` (level-aware mix), `Chỉ lật thẻ` (Flashcard Only), and `Chỉ gõ từ` (Typing Only) in `Ôn tập` or `Cài đặt` without resetting your active queue.
  - **Cloze Typing, Article & Gender Reflex, Multiple Choice:** Fill-in-the-blank from example sentences (with automatic `DirectTyping` fallback), `il/lo/la/l'` article reflex, masculine/feminine/plural reflex, and same-POS multiple choice.
  - **Forgiving Accent Grading & Mini Italian Accent Bar:** Accepts missing Italian accents with a gentle correction prompt (`perche` → `perché`) and provides a 1-tap `à è é ì ò ù '` accent bar above the input field.
- **5-Question Quick Practice Mode (`🎯 Luyện nhanh 5 câu`):** Launch a 5-card practice round directly from the Home dashboard ([`DashboardScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/DashboardScreen.kt)) after finishing your due batch—with zero impact on SRS intervals or daily streaks.
- **Deterministic Italian Article Phonology & Auto-Cleanup:** Enforces elidable vowel (`l'impasto`, `l'amica`), `lo`-cluster (`lo studente`, `uno zaino`), and plural `gli` (`gli impasti`, `gli studenti`) rules in [`ItalianWordFormatter.kt`](app/src/main/java/com/example/italianlearningapp/util/ItalianWordFormatter.kt), tightens AI prompt rules ([`AiDictionaryService.kt`](app/src/main/java/com/example/italianlearningapp/data/remote/AiDictionaryService.kt)), and repairs existing Room records in-place on upgrade.

## Highlights from v1.1.2
- **Smart Review Notification Guard & 30-Minute Snooze:** Suppresses chimes while actively reviewing in foreground ([`StudySessionState.kt`](app/src/main/java/com/example/italianlearningapp/notification/StudySessionState.kt)), enforces strict "Finish Current Batch First" scheduling with silent count updates & 15-minute cooldown ([`SrsNotificationCoordinator.kt`](app/src/main/java/com/example/italianlearningapp/notification/SrsNotificationCoordinator.kt)), and adds a **"Nhắc sau 30p"** snooze action ([`ReviewActionReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReviewActionReceiver.kt)).
- **Live Home Countdown & Auto Review Transition:** Displays a 1-second ticking tabular countdown (`tnum`) on the `"Bạn đã hoàn thành đợt ôn!"` card and automatically transitions into `"Ôn tập ngay!"` at `00:00` via reactive `nowMillisFlow` ([`HomeViewModel.kt`](app/src/main/java/com/example/italianlearningapp/ui/viewmodel/HomeViewModel.kt), [`DashboardScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/DashboardScreen.kt)).

## Highlights from v1.1.1
- **Updated Launcher & Notification Icons:** Adaptive launcher icon (including monochrome themed icon) and dedicated monochrome status-bar notification icon ([`ic_launcher.xml`](app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml), [`ic_stat_italiano.xml`](app/src/main/res/drawable/ic_stat_italiano.xml)).
- **First-Launch Permission Onboarding:** MochiMochi-styled guided setup for notifications, exact alarms, and battery optimization on first open ([`PermissionOnboardingScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/onboarding/PermissionOnboardingScreen.kt)).
- **Gender Toggle (`♂ Đực` / `♀ Cái` & Plurals):** Switch masculine/feminine and plural forms directly in Study cards, Notebook (`Sổ từ`), and Word Detail 2×2 grid ([`GenderFormsComponents.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/GenderFormsComponents.kt), [`GenderFormsHelper.kt`](app/src/main/java/com/example/italianlearningapp/domain/GenderFormsHelper.kt)).
- **Duplicate Article Fix:** Unified article normalization (`ItalianWordFormatter`) across AI parsing, TTS, UI, and one-time DB cleanup preventing duplicates like `il il cibo` or `l' abitudine` ([`ItalianWordFormatter.kt`](app/src/main/java/com/example/italianlearningapp/domain/ItalianWordFormatter.kt)).
- **Safe In-Place Updates:** Strict non-destructive Room migration chain (`v1` → `v7`, zero destructive fallbacks) and strict release keystore signing guard to preserve user vocabulary and SRS progress across APK upgrades.

---

## Core Features

### 1. MochiMochi-Style Dashboard & 5 Memory Levels
- Warm, gamified UI with Light (default cream `#FFFDF7`) and Soft Dark (`#14171F`) themes toggleable in Settings ([`Theme.kt`](app/src/main/java/com/example/italianlearningapp/ui/theme/Theme.kt), [`ChunkyButton.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/ChunkyButton.kt)).
- Visualizes vocabulary mastery across **5 Memory Levels** (`Cấp 1` → `Cấp 5`) and tracks daily study streaks ([`DashboardScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/dashboard/DashboardScreen.kt), [`MemoryLevel.kt`](app/src/main/java/com/example/italianlearningapp/domain/MemoryLevel.kt), [`StudyStreakPreferences.kt`](app/src/main/java/com/example/italianlearningapp/data/local/StudyStreakPreferences.kt)).

### 2. Swipe Left / Right Adaptive SRS (`SrsScheduler`)
- Tinder-style flashcard review in [`StudyScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/study/StudyScreen.kt): swipe **Right (`Nhớ ✓`)** or **Left (`Quên ✕`)**, with one-handed bottom controls and **Undo**.
- Tracks per-word `rememberCount` and `forgetCount` in [`SrsProgressEntity.kt`](app/src/main/java/com/example/italianlearningapp/data/local/SrsProgressEntity.kt) and dynamically scales review intervals in [`SrsScheduler.kt`](app/src/main/java/com/example/italianlearningapp/domain/SrsScheduler.kt), prioritizing struggling words and requeuing forgotten cards within the active session.

### 3. Live Countdown & Exact "Keng" Chime SRS Notifications
- Dynamic SRS notification coordinator ([`SrsNotificationCoordinator.kt`](app/src/main/java/com/example/italianlearningapp/notification/SrsNotificationCoordinator.kt)) using two dedicated channels:
  - **Channel A (Persistent Live Countdown):** Non-dismissible ongoing countdown synced to the exact earliest upcoming review timestamp (auto-reposted if dismissed via [`CountdownDismissedReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/CountdownDismissedReceiver.kt)).
  - **Channel B (Due Review Alert):** Fires right as the countdown reaches `00:00` with a custom crisp `"keng"` chime ([`review_keng.wav`](app/src/main/res/raw/review_keng.wav)) and direct **"Đã nhớ"** / **"Ôn lại"** action buttons ([`ReviewActionReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReviewActionReceiver.kt)).
- Backed by `AlarmManager` exact alarms, a `WorkManager` periodic fallback ([`ReminderFallbackWorker.kt`](app/src/main/java/com/example/italianlearningapp/notification/ReminderFallbackWorker.kt)), and automatic rescheduling on reboot ([`BootCompletedReceiver.kt`](app/src/main/java/com/example/italianlearningapp/notification/BootCompletedReceiver.kt)).

### 4. Wiktionary + Groq Grounded Multi-Sense AI (`WiktionaryService` & `AiDictionaryService`)
- Grounds AI generation with live Italian definitions from **Wiktionary REST API** ([`WiktionaryService.kt`](app/src/main/java/com/example/italianlearningapp/data/remote/WiktionaryService.kt)), automatically following inflected forms to their base lemma (e.g., `frequentata` → `frequentato` → `frequentare`).
- Produces full multi-sense dictionary entries grouped by part of speech with natural Vietnamese meanings, collocations, synonyms, and per-sense examples ([`WordSensesBottomSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/WordSensesBottomSheet.kt)).
- **Rate-Limit & JSON Resilience** ([`AiDictionaryService.kt`](app/src/main/java/com/example/italianlearningapp/data/remote/AiDictionaryService.kt)):
  - Trims Wiktionary context (`<= 1,200` chars) and balances `max_completion_tokens = 2500` (`reasoning_effort = "low"`) for Groq's free tier.
  - Handles HTTP `429` automatically with `Retry-After` / `try again in Xs` retry or instant fallback from `openai/gpt-oss-120b` to `openai/gpt-oss-20b` when wait > `10s`.
  - Resilient parser strips `<think>...</think>`, markdown fences, stray prose, single-key wrappers, and root arrays cleanly.
- **Ask AI (`askAiAboutWord`)**: interactive Italian grammar & nuance Q&A during study sessions.

### 5. Preposition Contrasts (`preposition_guide`)
- Automatically highlights essential Italian preposition contrasts (e.g., `andare a` vs `in` vs `da`, `pensare a` vs `di`, `parlare di` vs `con`) with a dynamic **"🔀 Giới từ: a • in • da"** pill on study cards and an inline section in Word Detail ([`PrepositionGuideComponents.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/PrepositionGuideComponents.kt)).
- Includes a warm-yellow `"💡 Mẹo phân biệt nhanh"` callout, color-coded preposition cards, and per-example Italian TTS playback.

### 6. Related Words & Auto-Lemma Background Queue
- Discovers base lemmas and 3–5 related Italian words (word family, synonyms, antonyms, phrases) when creating a card ([`RelatedWordsComponents.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/RelatedWordsComponents.kt)).
- Supports optional **Auto-Add Lemma** and 1-tap related-word selection processed sequentially in the background with token-aware Groq rate-limit pacing (`x-ratelimit-remaining-tokens` live cooldown).

### 7. Enrichment Status Indicators & Batch Update (`Sổ từ`)
- Tracks dictionary completeness via `enrichmentVersion` ([`WordEnrichmentStatus.kt`](app/src/main/java/com/example/italianlearningapp/domain/WordEnrichmentStatus.kt)), displaying `✓ Đủ nghĩa (N)` (with `🔀` when a preposition guide exists) or `⚠ Chưa đủ nghĩa` + 1-tap `✨` single-word enrichment on every card in [`HomeScreen.kt`](app/src/main/java/com/example/italianlearningapp/ui/home/HomeScreen.kt).
- Includes `"Chưa đủ nghĩa"` / `"Đủ nghĩa"` filter chips and a cancellable, rate-limit-aware **"✨ Cập nhật tất cả"** batch updater that enriches older words while strictly preserving all SRS progress.

### 8. Verb Conjugation Access Everywhere (`ConjugationBottomSheet`)
- Interactive 8-tense × 6-person conjugation sheet ([`ConjugationBottomSheet.kt`](app/src/main/java/com/example/italianlearningapp/ui/components/ConjugationBottomSheet.kt)) with tap-to-speak Italian TTS:
  - **Basic:** *Presente*, *Passato Prossimo*, *Imperfetto*, *Futuro Semplice*
  - **Advanced:** *Futuro Anteriore*, *Condizionale Presente*, *Congiuntivo Presente*, *Congiuntivo Imperfetto*
- Accessible directly from `Ôn tập`, `Sổ từ` verb cards (`📖 Chia động từ`), and `Chi tiết & Chỉnh sửa` (with 1-tap AI loading when a manually added verb lacks conjugation data).

### 9. Italian Text-to-Speech (`ItalianTtsManager`)
- Native Android `TextToSpeech` configured for `Locale.ITALIAN` ([`ItalianTtsManager.kt`](app/src/main/java/com/example/italianlearningapp/util/ItalianTtsManager.kt)) with normal & slow playback modes and automatic article prepending.

---

## Hướng dẫn cài đặt & Kích hoạt AI miễn phí (Groq API)

### Bước 1: Cài đặt APK trên Android
1. Tải file `.apk` về điện thoại Android (Android 7.0 / API 24 trở lên).
2. Mở file APK; nếu hệ thống hỏi quyền, hãy bật **"Cho phép cài đặt ứng dụng từ nguồn này"** (*Install unknown apps*).
3. **Lưu ý cho máy Samsung (One UI):** Để đồng hồ đếm ngược và tiếng chuông *"keng"* nhắc ôn tập hoạt động đúng từng giây, hãy vào **Cài đặt (⚙)** trong app → bấm **"Tắt giới hạn pin Samsung (One UI)"** và chọn **Không bị hạn chế (*Unrestricted*)**.

### Bước 2: Tạo API Key miễn phí trên Groq
1. Truy cập [`https://console.groq.com/keys`](https://console.groq.com/keys) (có thể mở nhanh bằng nút **"Lấy API Key Groq miễn phí"** ngay trong phần Cài đặt của app).
2. Đăng nhập bằng tài khoản **Google** hoặc **GitHub** (hoàn toàn miễn phí, **không cần thẻ thanh toán**).
3. Bấm **Create API Key**, đặt tên bất kỳ rồi sao chép chuỗi key vừa tạo (bắt đầu bằng `gsk_...`).

### Bước 3: Nhập API Key vào ứng dụng
1. Mở app **Italian SRS** → chuyển sang tab **Cài đặt (⚙)**.
2. Kéo tới mục **Cấu hình AI (Groq / OpenAI-Compatible)**.
3. Bấm nút **Dán** để dán nhanh chuỗi `gsk_...` vừa sao chép (hoặc tự nhập vào ô **API Key**).
4. Giữ nguyên Model mặc định **`openai/gpt-oss-120b`** và bấm **Kiểm tra kết nối** để xác nhận hiển thị *"Kết nối thành công!"*.

### Mẹo & Bảo mật
- **Bảo mật API Key cục bộ:** API Key bạn nhập được mã hóa cục bộ trên thiết bị bằng **Android Keystore (`AES/GCM/NoPadding`)** trong `italian_ai_config_prefs.xml` và được **loại trừ rõ ràng khỏi Android Auto Backup (`backup_rules.xml`) lẫn sao lưu đám mây / chuyển thiết bị (`data_extraction_rules.xml`)**. Ứng dụng chỉ cho phép kết nối tới **Base URL sử dụng giao thức `https://`** và bản phát hành (`release`) không bao giờ nhúng sẵn API Key của nhà phát triển.
- **Dữ liệu học ngoại tuyến & truy vấn AI bên ngoài:** Toàn bộ thẻ từ vựng, lịch ôn SRS và bài tập Active Recall lưu và chạy **100% offline trong Room** trên điện thoại. Khi bạn chủ động dùng tính năng tạo/làm giàu từ bằng AI hoặc **Hỏi AI**, ứng dụng sẽ gửi từ tiếng Ý / câu hỏi đó trực tiếp tới nhà cung cấp AI bên ngoài mà bạn đã cấu hình (Groq/OpenRouter/DeepSeek) và tra cứu Wiktionary REST API để đối chiếu định nghĩa.
- **Tự động tránh lỗi giới hạn tốc độ (`429`):** App tự động tối ưu lượng token, chờ nạp hạn mức hoặc chuyển dự phòng sang **`openai/gpt-oss-20b`** khi Groq bận; bạn cũng có thể chọn nhanh chip **`openai/gpt-oss-20b`** hoặc **`qwen/qwen3.8-27b`** trong **Cài đặt**.

---

## Tech Stack

- **Language**: Kotlin (`2.2.10`), Coroutines & Flow, Kotlinx Serialization (`1.9.0`)
- **UI**: Jetpack Compose (BOM `2026.02.01`), Material 3, Light & Soft Dark themes
- **Local Persistence**: Room (`2.8.5`) with KSP and non-destructive schema migrations `v1` → `v10` ([`AppDatabase.kt`](app/src/main/java/com/example/italianlearningapp/data/local/AppDatabase.kt))
- **Networking**: OkHttp (`5.5.1`) + Wiktionary REST v1 + OpenAI-compatible Chat Completions
- **Background Scheduling**: `AlarmManager`, `WorkManager` (`2.12.0`), `BroadcastReceiver`
- **Build & SDK**: AGP `9.5.3`, `minSdk 24`, `compileSdk 37`, `targetSdk 37`, Java 11

---

## Developer Setup & Build

### Local Debug API Key (Optional)
For local development builds (`debug` only), you can optionally add `AI_API_KEY=...` to `local.properties` (ignored by `.gitignore`). Note that `release` builds explicitly leave `BuildConfig.AI_API_KEY` empty (`""`) so end users bring their own key via **Settings**.

### Build & Test Commands
```bash
# Run all unit tests (including real SQLite v1->v8 and v7->v8 migration tests)
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (requires local keystore.properties & release-keystore.jks)
./gradlew assembleRelease
```

---

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.
