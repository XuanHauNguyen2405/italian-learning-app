package com.example.italianlearningapp.data.backup

import androidx.room.withTransaction
import com.example.italianlearningapp.BuildConfig
import com.example.italianlearningapp.data.local.AppDatabase
import com.example.italianlearningapp.data.local.SrsProgressEntity
import com.example.italianlearningapp.data.local.StudyStreakPreferences
import com.example.italianlearningapp.data.local.StudyStreakSnapshot
import com.example.italianlearningapp.data.local.VerbConjugationEntity
import com.example.italianlearningapp.data.local.WordEntity
import com.example.italianlearningapp.data.local.WordFacetEntity
import com.example.italianlearningapp.data.repository.WordRepository
import com.example.italianlearningapp.notification.ReminderPreferences
import com.example.italianlearningapp.notification.StudySessionOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.Calendar
import java.util.Locale

class BackupManager(
    private val database: AppDatabase,
    private val reminderPreferences: ReminderPreferences,
    private val streakPreferences: StudyStreakPreferences? = null,
    private val appVersion: String = BuildConfig.VERSION_NAME,
    private val onDataRestored: () -> Unit = {}
) {

    suspend fun exportBackup(
        outputStream: OutputStream,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = database.withTransaction {
                val wordDao = database.wordDao()
                val reviewLogDao = database.reviewLogDao()
                val wordFacetDao = database.wordFacetDao()

                val words = wordDao.getAllWordEntitiesOnce().map(BackupWordRecord::fromEntity)
                val srsProgress = wordDao.getAllSrsProgressOnce()
                    .map(BackupSrsProgressRecord::fromEntity)
                val conjugations = wordDao.getAllVerbConjugationsOnce()
                    .map(BackupVerbConjugationRecord::fromEntity)
                val reviewLogs = reviewLogDao.getAllLogsOnce()
                    .map(BackupReviewLogRecord::fromEntity)
                val wordFacets = wordFacetDao.getAllFacetsOnce()
                    .map(BackupWordFacetRecord::fromEntity)

                BackupPayload(
                    format = BackupConstants.FORMAT,
                    backupVersion = BackupConstants.BACKUP_VERSION,
                    dbSchemaVersion = AppDatabase.CURRENT_VERSION,
                    appVersion = appVersion,
                    exportedAtMillis = nowMillis,
                    words = words,
                    srsProgress = srsProgress,
                    verbConjugations = conjugations,
                    reviewLogs = reviewLogs,
                    wordFacets = wordFacets,
                    preferences = buildAllowlistedPreferences()
                )
            }

            val encoded = BackupSerializer.encode(payload)
            outputStream.write(encoded.toByteArray(Charsets.UTF_8))
            outputStream.flush()

            reminderPreferences.setLastBackupAtMillis(nowMillis)

            BackupSummary(
                exportedAtMillis = nowMillis,
                wordsCount = payload.words.size,
                srsProgressCount = payload.srsProgress.size,
                verbConjugationsCount = payload.verbConjugations.size,
                reviewLogsCount = payload.reviewLogs.size,
                wordFacetsCount = payload.wordFacets.size,
                includesPreferences = payload.preferences != null
            )
        }
    }

    suspend fun inspectBackup(
        inputStream: InputStream
    ): Result<BackupPreview> = withContext(Dispatchers.IO) {
        BackupSerializer.parseAndValidate(inputStream).map { payload ->
            BackupPreview(
                payload = payload,
                exportedAtMillis = payload.exportedAtMillis,
                appVersion = payload.appVersion,
                dbSchemaVersion = payload.dbSchemaVersion,
                wordsCount = payload.words.size,
                verbConjugationsCount = payload.verbConjugations.size,
                reviewLogsCount = payload.reviewLogs.size,
                wordFacetsCount = payload.wordFacets.size,
                hasPreferences = payload.preferences != null
            )
        }
    }

    suspend fun importBackup(
        payload: BackupPayload,
        mode: RestoreMode,
        restorePreferences: Boolean = true,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<BackupImportSummary> = withContext(Dispatchers.IO) {
        val validated = BackupSerializer.validatePayload(payload)
        if (validated.isFailure) {
            return@withContext Result.failure(validated.exceptionOrNull()!!)
        }
        val safePayload = validated.getOrThrow()

        runCatching {
            val summary = database.withTransaction {
                when (mode) {
                    RestoreMode.REPLACE_ALL -> importReplaceAll(safePayload, nowMillis)
                    RestoreMode.MERGE -> importMerge(safePayload, nowMillis)
                }
            }

            val appliedPreferences = if (restorePreferences && safePayload.preferences != null) {
                applyAllowlistedPreferences(
                    prefs = safePayload.preferences,
                    mode = mode,
                    nowMillis = nowMillis
                )
                true
            } else {
                false
            }

            onDataRestored()
            summary.copy(preferencesRestored = appliedPreferences)
        }
    }

    private suspend fun importReplaceAll(
        payload: BackupPayload,
        nowMillis: Long
    ): BackupImportSummary {
        val wordDao = database.wordDao()
        val reviewLogDao = database.reviewLogDao()
        val wordFacetDao = database.wordFacetDao()

        // FK-safe deletion order (children first, then words)
        wordFacetDao.deleteAllFacets()
        reviewLogDao.deleteAllLogs()
        wordDao.deleteAllVerbConjugations()
        wordDao.deleteAllSrsProgress()
        wordDao.deleteAllWords()

        val idMap = LinkedHashMap<Long, Long>(payload.words.size)
        var insertedWordsCount = 0
        for (backupWord in payload.words) {
            val entity = backupWord.toEntity(idOverride = 0L)
            val newId = wordDao.insertWord(entity)
            idMap[backupWord.id] = newId
            insertedWordsCount++
        }

        var skippedOrphanCount = 0
        var updatedSrsCount = 0
        val mappedWordIdsWithSrs = HashSet<Long>(payload.srsProgress.size)
        for (backupSrs in payload.srsProgress) {
            val mappedId = idMap[backupSrs.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            wordDao.insertSrsProgress(backupSrs.toEntity(mappedId))
            mappedWordIdsWithSrs.add(mappedId)
            updatedSrsCount++
        }

        // Ensure every inserted word has a valid SRS row so INNER JOIN queries always display it
        for (newWordId in idMap.values) {
            if (newWordId !in mappedWordIdsWithSrs) {
                wordDao.insertSrsProgress(
                    SrsProgressEntity(
                        wordId = newWordId,
                        nextReviewAt = nowMillis
                    )
                )
            }
        }

        var importedConjugationsCount = 0
        for (backupConj in payload.verbConjugations) {
            val mappedId = idMap[backupConj.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            wordDao.insertVerbConjugation(backupConj.toEntity(mappedId))
            importedConjugationsCount++
        }

        val logsToInsert = ArrayList<com.example.italianlearningapp.data.local.ReviewLogEntity>(
            payload.reviewLogs.size
        )
        for (backupLog in payload.reviewLogs) {
            val mappedId = idMap[backupLog.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            logsToInsert.add(backupLog.toEntity(mappedId))
        }
        if (logsToInsert.isNotEmpty()) {
            reviewLogDao.insertAll(logsToInsert)
        }

        val facetsToInsert = ArrayList<WordFacetEntity>(payload.wordFacets.size)
        for (backupFacet in payload.wordFacets) {
            val mappedId = idMap[backupFacet.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            facetsToInsert.add(backupFacet.toEntity(mappedId))
        }
        if (facetsToInsert.isNotEmpty()) {
            wordFacetDao.upsertAll(facetsToInsert)
        }

        return BackupImportSummary(
            mode = RestoreMode.REPLACE_ALL,
            insertedWordsCount = insertedWordsCount,
            updatedWordsCount = 0,
            skippedWordsCount = 0,
            updatedSrsCount = updatedSrsCount,
            importedConjugationsCount = importedConjugationsCount,
            importedReviewLogsCount = logsToInsert.size,
            mergedFacetsCount = facetsToInsert.size,
            skippedOrphanCount = skippedOrphanCount,
            preferencesRestored = false
        )
    }

    private suspend fun importMerge(
        payload: BackupPayload,
        nowMillis: Long
    ): BackupImportSummary {
        val wordDao = database.wordDao()
        val reviewLogDao = database.reviewLogDao()
        val wordFacetDao = database.wordFacetDao()

        val localWords = wordDao.getAllWordEntitiesOnce()
        val localWordsByKey = LinkedHashMap<String, WordEntity>(localWords.size)
        for (word in localWords) {
            val key = WordRepository.normalizeItalianWordKey(word.italianWord)
            if (key.isNotEmpty() && !localWordsByKey.containsKey(key)) {
                localWordsByKey[key] = word
            }
        }

        val localSrsByWordId = wordDao.getAllSrsProgressOnce()
            .associateByTo(HashMap()) { it.wordId }
        val localConjugationsByWordId = wordDao.getAllVerbConjugationsOnce()
            .associateByTo(HashMap()) { it.wordId }
        val existingLogKeys = reviewLogDao.getAllLogsOnce()
            .mapTo(HashSet()) { Triple(it.wordId, it.reviewedAt, it.rating) }
        val localFacetsByKey = wordFacetDao.getAllFacetsOnce()
            .associateByTo(HashMap()) { it.wordId to it.facetKey }

        val idMap = LinkedHashMap<Long, Long>(payload.words.size)
        val newlyInsertedWordIds = HashSet<Long>()
        var insertedWordsCount = 0
        var updatedWordsCount = 0
        var skippedWordsCount = 0

        for (backupWord in payload.words) {
            val normalizedKey = WordRepository.normalizeItalianWordKey(backupWord.italianWord)
            val existingLocal = normalizedKey.takeIf { it.isNotEmpty() }?.let { localWordsByKey[it] }
            if (existingLocal == null) {
                val entity = backupWord.toEntity(idOverride = 0L)
                val newId = wordDao.insertWord(entity)
                val savedEntity = entity.copy(id = newId)
                idMap[backupWord.id] = newId
                newlyInsertedWordIds.add(newId)
                if (normalizedKey.isNotEmpty()) {
                    localWordsByKey[normalizedKey] = savedEntity
                }
                insertedWordsCount++
            } else {
                idMap[backupWord.id] = existingLocal.id
                val backfilled = backfillBlankMetadata(existingLocal, backupWord)
                if (backfilled != null) {
                    wordDao.updateWord(backfilled)
                    if (normalizedKey.isNotEmpty()) {
                        localWordsByKey[normalizedKey] = backfilled
                    }
                    updatedWordsCount++
                } else {
                    skippedWordsCount++
                }
            }
        }

        var skippedOrphanCount = 0
        var updatedSrsCount = 0
        for (backupSrs in payload.srsProgress) {
            val mappedId = idMap[backupSrs.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            val candidate = backupSrs.toEntity(mappedId)
            val localSrs = localSrsByWordId[mappedId]
            if (localSrs == null) {
                wordDao.insertSrsProgress(candidate)
                localSrsByWordId[mappedId] = candidate
                updatedSrsCount++
            } else if (shouldBackupSrsWin(local = localSrs, backup = candidate)) {
                wordDao.insertSrsProgress(candidate)
                localSrsByWordId[mappedId] = candidate
                updatedSrsCount++
            }
        }

        // Ensure newly inserted words always have an SRS row even if backup omitted srsProgress
        for (newId in newlyInsertedWordIds) {
            if (newId !in localSrsByWordId) {
                val defaultSrs = SrsProgressEntity(wordId = newId, nextReviewAt = nowMillis)
                wordDao.insertSrsProgress(defaultSrs)
                localSrsByWordId[newId] = defaultSrs
            }
        }

        var importedConjugationsCount = 0
        for (backupConj in payload.verbConjugations) {
            val mappedId = idMap[backupConj.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            if (mappedId !in localConjugationsByWordId) {
                val entity: VerbConjugationEntity = backupConj.toEntity(mappedId)
                wordDao.insertVerbConjugation(entity)
                localConjugationsByWordId[mappedId] = entity
                importedConjugationsCount++
            }
        }

        val newLogs = ArrayList<com.example.italianlearningapp.data.local.ReviewLogEntity>()
        for (backupLog in payload.reviewLogs) {
            val mappedId = idMap[backupLog.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            val dedupKey = Triple(mappedId, backupLog.reviewedAt, backupLog.rating)
            if (existingLogKeys.add(dedupKey)) {
                newLogs.add(backupLog.toEntity(mappedId))
            }
        }
        if (newLogs.isNotEmpty()) {
            reviewLogDao.insertAll(newLogs)
        }

        var mergedFacetsCount = 0
        val facetsToUpsert = ArrayList<WordFacetEntity>()
        for (backupFacet in payload.wordFacets) {
            val mappedId = idMap[backupFacet.wordId]
            if (mappedId == null) {
                skippedOrphanCount++
                continue
            }
            val candidate = backupFacet.toEntity(mappedId)
            val facetKey = mappedId to candidate.facetKey
            val localFacet = localFacetsByKey[facetKey]
            if (localFacet == null) {
                facetsToUpsert.add(candidate)
                localFacetsByKey[facetKey] = candidate
                mergedFacetsCount++
            } else {
                val merged = mergeFacet(local = localFacet, backup = candidate)
                if (merged != localFacet) {
                    facetsToUpsert.add(merged)
                    localFacetsByKey[facetKey] = merged
                    mergedFacetsCount++
                }
            }
        }
        if (facetsToUpsert.isNotEmpty()) {
            wordFacetDao.upsertAll(facetsToUpsert)
        }

        return BackupImportSummary(
            mode = RestoreMode.MERGE,
            insertedWordsCount = insertedWordsCount,
            updatedWordsCount = updatedWordsCount,
            skippedWordsCount = skippedWordsCount,
            updatedSrsCount = updatedSrsCount,
            importedConjugationsCount = importedConjugationsCount,
            importedReviewLogsCount = newLogs.size,
            mergedFacetsCount = mergedFacetsCount,
            skippedOrphanCount = skippedOrphanCount,
            preferencesRestored = false
        )
    }

    private fun buildAllowlistedPreferences(): BackupPreferences {
        val settings = reminderPreferences.getSettings()
        val streakSnapshot = streakPreferences?.captureSnapshot()
        return BackupPreferences(
            dailyReviewLimit = settings.dailyReviewLimit,
            dailyNewWordLimit = settings.dailyNewWordLimit,
            studySessionOrder = settings.studySessionOrder.key,
            desiredRetention = settings.desiredRetention,
            rescueDelayMinutes = settings.rescueDelayMinutes,
            showEnglishGloss = settings.showEnglishGloss,
            requireCorrectionOnTypingError = settings.requireCorrectionOnTypingError,
            atomicSensePrompts = settings.atomicSensePrompts,
            audioReviewDirection = settings.audioReviewDirection,
            audioThinkPauseSeconds = settings.audioThinkPauseSeconds,
            audioSpeechRate = settings.audioSpeechRate,
            audioIncludeExample = settings.audioIncludeExample,
            quietHoursEnabled = settings.quietHoursEnabled,
            quietHoursStartHour = settings.quietHoursStart.hour,
            quietHoursStartMinute = settings.quietHoursStart.minute,
            quietHoursEndHour = settings.quietHoursEnd.hour,
            quietHoursEndMinute = settings.quietHoursEnd.minute,
            streakCount = streakSnapshot?.streakCount,
            lastReviewDayKey = streakSnapshot?.lastReviewDayKey,
            reviewedTodayCount = streakSnapshot?.reviewedTodayCount
        )
    }

    private fun applyAllowlistedPreferences(
        prefs: BackupPreferences,
        mode: RestoreMode,
        nowMillis: Long
    ) {
        prefs.dailyReviewLimit?.let { reminderPreferences.setDailyReviewLimit(it) }
        prefs.dailyNewWordLimit?.let { reminderPreferences.setDailyNewWordLimit(it) }
        prefs.studySessionOrder?.let {
            reminderPreferences.setStudySessionOrder(StudySessionOrder.fromKey(it))
        }
        prefs.desiredRetention?.let { reminderPreferences.setDesiredRetention(it) }
        prefs.rescueDelayMinutes?.let { reminderPreferences.setRescueDelayMinutes(it) }
        prefs.showEnglishGloss?.let { reminderPreferences.setShowEnglishGlossEnabled(it) }
        prefs.requireCorrectionOnTypingError?.let {
            reminderPreferences.setRequireCorrectionOnTypingError(it)
        }
        prefs.atomicSensePrompts?.let { reminderPreferences.setAtomicSensePromptsEnabled(it) }
        prefs.audioReviewDirection?.let { reminderPreferences.setAudioReviewDirection(it) }
        prefs.audioThinkPauseSeconds?.let { reminderPreferences.setAudioThinkPauseSeconds(it) }
        prefs.audioSpeechRate?.let { reminderPreferences.setAudioSpeechRate(it) }
        prefs.audioIncludeExample?.let { reminderPreferences.setAudioIncludeExample(it) }
        prefs.quietHoursEnabled?.let { reminderPreferences.setQuietHoursEnabled(it) }
        if (prefs.quietHoursStartHour != null && prefs.quietHoursStartMinute != null) {
            reminderPreferences.setQuietHoursStart(
                hour = prefs.quietHoursStartHour,
                minute = prefs.quietHoursStartMinute
            )
        }
        if (prefs.quietHoursEndHour != null && prefs.quietHoursEndMinute != null) {
            reminderPreferences.setQuietHoursEnd(
                hour = prefs.quietHoursEndHour,
                minute = prefs.quietHoursEndMinute
            )
        }

        val streakPrefs = streakPreferences
        if (streakPrefs != null &&
            prefs.streakCount != null &&
            prefs.lastReviewDayKey != null &&
            prefs.reviewedTodayCount != null
        ) {
            val backupSnapshot = StudyStreakSnapshot(
                streakCount = prefs.streakCount.coerceAtLeast(0),
                lastReviewDayKey = prefs.lastReviewDayKey,
                reviewedTodayCount = prefs.reviewedTodayCount.coerceAtLeast(0)
            )
            if (mode == RestoreMode.REPLACE_ALL) {
                streakPrefs.restoreSnapshot(backupSnapshot, nowMillis)
            } else {
                val localSnapshot = streakPrefs.captureSnapshot()
                val shouldApply = backupSnapshot.lastReviewDayKey > localSnapshot.lastReviewDayKey ||
                    (backupSnapshot.lastReviewDayKey == localSnapshot.lastReviewDayKey &&
                        (backupSnapshot.streakCount > localSnapshot.streakCount ||
                            backupSnapshot.reviewedTodayCount > localSnapshot.reviewedTodayCount))
                if (shouldApply) {
                    streakPrefs.restoreSnapshot(backupSnapshot, nowMillis)
                }
            }
        }
    }

    companion object {
        internal fun backfillBlankMetadata(
            local: WordEntity,
            backup: BackupWordRecord
        ): WordEntity? {
            var changed = false

            val newArticle = if (local.article.isNullOrBlank() && !backup.article.isNullOrBlank()) {
                changed = true
                backup.article.trim()
            } else {
                local.article
            }
            val newEnglish = if (local.englishMeaning.isBlank() && backup.englishMeaning.isNotBlank()) {
                changed = true
                backup.englishMeaning.trim()
            } else {
                local.englishMeaning
            }
            val newNuance = if (local.nuanceNote.isBlank() && backup.nuanceNote.isNotBlank()) {
                changed = true
                backup.nuanceNote.trim()
            } else {
                local.nuanceNote
            }
            val newExamples = if (isEmptyJsonArray(local.examplesJson) && !isEmptyJsonArray(backup.examplesJson)) {
                changed = true
                backup.examplesJson
            } else {
                local.examplesJson
            }
            val newLemma = if (local.lemma.isNullOrBlank() && !backup.lemma.isNullOrBlank()) {
                changed = true
                backup.lemma.trim()
            } else {
                local.lemma
            }
            val newSenses = if (isEmptyJsonArray(local.sensesJson) && !isEmptyJsonArray(backup.sensesJson)) {
                changed = true
                backup.sensesJson
            } else {
                local.sensesJson
            }
            val newRelated = if (isEmptyJsonArray(local.relatedWordsJson) && !isEmptyJsonArray(backup.relatedWordsJson)) {
                changed = true
                backup.relatedWordsJson
            } else {
                local.relatedWordsJson
            }
            val newPrepGuide = if (local.prepositionGuideJson.isBlank() && backup.prepositionGuideJson.isNotBlank()) {
                changed = true
                backup.prepositionGuideJson
            } else {
                local.prepositionGuideJson
            }
            val newGenderForms = if (local.genderFormsJson.isBlank() && backup.genderFormsJson.isNotBlank()) {
                changed = true
                backup.genderFormsJson
            } else {
                local.genderFormsJson
            }

            if (!changed) return null

            return local.copy(
                article = newArticle,
                englishMeaning = newEnglish,
                nuanceNote = newNuance,
                examplesJson = newExamples,
                lemma = newLemma,
                sensesJson = newSenses,
                relatedWordsJson = newRelated,
                prepositionGuideJson = newPrepGuide,
                genderFormsJson = newGenderForms,
                enrichmentVersion = maxOf(local.enrichmentVersion, backup.enrichmentVersion)
            )
        }

        internal fun shouldBackupSrsWin(
            local: SrsProgressEntity,
            backup: SrsProgressEntity
        ): Boolean {
            val localReviewed = local.lastReviewedAt ?: Long.MIN_VALUE
            val backupReviewed = backup.lastReviewedAt ?: Long.MIN_VALUE
            if (backupReviewed != localReviewed) {
                return backupReviewed > localReviewed
            }
            val localTotal = local.rememberCount + local.forgetCount
            val backupTotal = backup.rememberCount + backup.forgetCount
            if (backupTotal != localTotal) {
                return backupTotal > localTotal
            }
            return backup.repetitions > local.repetitions
        }

        internal fun mergeFacet(
            local: WordFacetEntity,
            backup: WordFacetEntity
        ): WordFacetEntity {
            val localTested = local.lastTestedAt ?: Long.MIN_VALUE
            val backupTested = backup.lastTestedAt ?: Long.MIN_VALUE
            val mergedLastTestedAt = when {
                local.lastTestedAt == null -> backup.lastTestedAt
                backup.lastTestedAt == null -> local.lastTestedAt
                else -> maxOf(local.lastTestedAt, backup.lastTestedAt)
            }
            val mergedMastered = when {
                backupTested > localTested -> backup.isMastered
                localTested > backupTested -> local.isMastered
                else -> local.isMastered || backup.isMastered
            }
            return local.copy(
                passCount = maxOf(local.passCount, backup.passCount),
                failCount = maxOf(local.failCount, backup.failCount),
                isMastered = mergedMastered,
                lastTestedAt = mergedLastTestedAt
            )
        }

        internal fun defaultBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val datePart = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
            return "${BackupConstants.DEFAULT_FILE_PREFIX}$datePart.json"
        }

        private fun isEmptyJsonArray(raw: String): Boolean {
            val trimmed = raw.trim()
            return trimmed.isEmpty() || trimmed == "[]"
        }
    }
}
