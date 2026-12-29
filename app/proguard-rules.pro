# =====================================================================
# Italian SRS (v1.4.4) — R8 / ProGuard Keep Rules
# =====================================================================

# --- Kotlinx Serialization (@Serializable models & generated serializers) ---
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class com.example.italianlearningapp.data.remote.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.italianlearningapp.data.local.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.italianlearningapp.data.backup.**$$serializer { *; }

-keepclassmembers class com.example.italianlearningapp.data.remote.** {
    *** Companion;
}
-keepclassmembers class com.example.italianlearningapp.data.local.** {
    *** Companion;
}
-keepclassmembers class com.example.italianlearningapp.data.backup.** {
    *** Companion;
}

-keepclasseswithmembers class com.example.italianlearningapp.data.remote.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.example.italianlearningapp.data.local.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.example.italianlearningapp.data.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Explicitly preserve all flashcard, multi-sense, related-word, preposition, gender & conjugation DTOs
-keep class com.example.italianlearningapp.data.remote.WordSense { *; }
-keep class com.example.italianlearningapp.data.remote.RelatedWordSuggestion { *; }
-keep class com.example.italianlearningapp.data.remote.PrepositionGuide { *; }
-keep class com.example.italianlearningapp.data.remote.PrepositionUsage { *; }
-keep class com.example.italianlearningapp.data.remote.GenderForms { *; }
-keep class com.example.italianlearningapp.data.remote.GeminiFlashcardResponse { *; }
-keep class com.example.italianlearningapp.data.remote.GeminiExampleDto { *; }
-keep class com.example.italianlearningapp.data.remote.GeminiConjugationDto { *; }
-keep class com.example.italianlearningapp.data.remote.GeminiTensesDto { *; }
-keep class com.example.italianlearningapp.data.remote.GeminiTensePersonsDto { *; }
-keep class com.example.italianlearningapp.data.remote.OpenAiChatCompletionResponse { *; }
-keep class com.example.italianlearningapp.data.remote.OpenAiChoice { *; }
-keep class com.example.italianlearningapp.data.remote.OpenAiMessage { *; }
-keep class com.example.italianlearningapp.data.remote.OpenAiApiError { *; }
-keep class com.example.italianlearningapp.data.local.BilingualExample { *; }

# --- Room Database Entities, DAOs, Generated Impls & Migrations ---
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.italianlearningapp.data.local.AppDatabase { *; }
-keep class com.example.italianlearningapp.data.local.AppDatabase_Impl { *; }
-keep class com.example.italianlearningapp.data.local.WordEntity { *; }
-keep class com.example.italianlearningapp.data.local.VerbConjugationEntity { *; }
-keep class com.example.italianlearningapp.data.local.SrsProgressEntity { *; }
-keep class com.example.italianlearningapp.data.local.WordWithDetails { *; }
-keep interface com.example.italianlearningapp.data.local.WordDao { *; }
-keep class com.example.italianlearningapp.data.local.WordDao_Impl { *; }
-keep class * extends androidx.room.migration.Migration { *; }

# --- OkHttp / Okio / Wiktionary & AI Clients ---
-keep class com.example.italianlearningapp.data.remote.WiktionaryService { *; }
-keep class com.example.italianlearningapp.data.remote.AiDictionaryService { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- WorkManager Workers ---
-keep class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.italianlearningapp.notification.ReminderFallbackWorker { *; }

# --- BroadcastReceivers (Alarms, Notification Actions, Countdown Re-post & Boot) ---
-keep class * extends android.content.BroadcastReceiver {
    public <init>();
}
-keep class com.example.italianlearningapp.notification.ReminderAlarmReceiver { *; }
-keep class com.example.italianlearningapp.notification.ReviewActionReceiver { *; }
-keep class com.example.italianlearningapp.notification.CountdownDismissedReceiver { *; }
-keep class com.example.italianlearningapp.notification.BootCompletedReceiver { *; }
