package com.example.italianlearningapp.data.backfill

import com.example.italianlearningapp.data.local.BilingualExample
import com.example.italianlearningapp.data.local.WordWithDetails
import com.example.italianlearningapp.data.remote.AiBatchError
import com.example.italianlearningapp.data.remote.AiDictionaryService
import com.example.italianlearningapp.data.remote.EnglishGlossBatchInput
import com.example.italianlearningapp.data.remote.EnglishGlossBatchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean

data class BackfillProgressState(
    val isRunning: Boolean = false,
    val processedCount: Int = 0,
    val updatedCount: Int = 0,
    val failedCount: Int = 0,
    val totalRemainingAtStart: Int = 0,
    val currentChunk: Int = 0,
    val totalChunks: Int = 0,
    val waitSeconds: Int? = null,
    val statusMessage: String? = null,
    val isCompleted: Boolean = false,
    val isAuthError: Boolean = false,
    val failedWordIds: Set<Long> = emptySet()
)

/**
 * Resumable continuous runner that backfills `words.englishMeaning` across ALL missing words
 * in lightweight JSON-array batches with per-batch atomic persistence, cooperative cancellation,
 * rate-limit Retry-After / exponential backoff, and single-level chunk splitting on parse errors.
 */
class EnglishBackfillRunner(
    private val loadMissingWords: suspend () -> List<WordWithDetails>,
    private val fetchBatch: suspend (List<EnglishGlossBatchInput>) -> Result<List<EnglishGlossBatchResult>>,
    private val persistBatch: suspend (Map<Long, String>) -> Int,
    private val json: Json = AiDictionaryService.defaultJson(),
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val batchSize: Int = BATCH_SIZE,
    private val interChunkDelayMs: Long = INTER_CHUNK_DELAY_MS
) {
    private val _state = MutableStateFlow(BackfillProgressState())
    val state: StateFlow<BackfillProgressState> = _state.asStateFlow()

    private val cancelRequested = AtomicBoolean(false)

    fun cancel() {
        cancelRequested.set(true)
    }

    suspend fun run(onlyWordIds: Set<Long>? = null): BackfillProgressState {
        if (_state.value.isRunning) return _state.value
        cancelRequested.set(false)

        val candidates = loadMissingWords()
            .filter { it.word.englishMeaning.isBlank() }
            .filter { onlyWordIds == null || it.word.id in onlyWordIds }
            .distinctBy { it.word.id }

        if (candidates.isEmpty()) {
            val doneState = BackfillProgressState(
                isRunning = false,
                processedCount = 0,
                updatedCount = 0,
                failedCount = 0,
                totalRemainingAtStart = 0,
                currentChunk = 0,
                totalChunks = 0,
                waitSeconds = null,
                statusMessage = "Tất cả từ đã có nghĩa tiếng Anh ✓",
                isCompleted = true,
                isAuthError = false,
                failedWordIds = emptySet()
            )
            _state.value = doneState
            return doneState
        }

        val safeBatchSize = batchSize.coerceAtLeast(1)
        val chunks = candidates.chunked(safeBatchSize)
        val totalRemainingAtStart = candidates.size
        val totalChunks = chunks.size

        val attemptedIds = mutableSetOf<Long>()
        val failedIds = linkedSetOf<Long>()
        var processedCount = 0
        var updatedCount = 0
        var fatalAuthMessage: String? = null
        var stoppedByCancel = false

        _state.value = BackfillProgressState(
            isRunning = true,
            processedCount = 0,
            updatedCount = 0,
            failedCount = 0,
            totalRemainingAtStart = totalRemainingAtStart,
            currentChunk = 1,
            totalChunks = totalChunks,
            waitSeconds = null,
            statusMessage = "Đang xử lý lô 1/$totalChunks...",
            isCompleted = false,
            isAuthError = false,
            failedWordIds = emptySet()
        )

        try {
            for ((chunkIndex, rawChunk) in chunks.withIndex()) {
                if (cancelRequested.get()) {
                    stoppedByCancel = true
                    break
                }
                currentCoroutineContext().ensureActive()

                val chunk = rawChunk.filter { it.word.id !in attemptedIds }
                if (chunk.isEmpty()) continue

                val displayChunk = chunkIndex + 1
                _state.value = _state.value.copy(
                    currentChunk = displayChunk,
                    waitSeconds = null,
                    statusMessage = "Đang xử lý lô $displayChunk/$totalChunks..."
                )

                val chunkResult = processChunkWithSplitFallback(
                    chunk = chunk,
                    allowSplit = true,
                    onWaitTick = { sec ->
                        _state.value = _state.value.copy(
                            currentChunk = displayChunk,
                            waitSeconds = sec,
                            statusMessage = "Tạm chờ giới hạn API • tiếp tục sau ${sec}s"
                        )
                    }
                )

                // Mark every word in this chunk as attempted so none can loop infinitely.
                chunk.forEach { attemptedIds.add(it.word.id) }

                if (chunkResult.fatalAuthMessage != null) {
                    fatalAuthMessage = chunkResult.fatalAuthMessage
                    // Persist any partial sub-chunk updates that succeeded before the fatal error.
                    if (chunkResult.updates.isNotEmpty()) {
                        val saved = persistBatch(chunkResult.updates)
                        updatedCount += saved
                        processedCount += chunkResult.updates.size
                    }
                    break
                }

                if (cancelRequested.get()) {
                    if (chunkResult.updates.isNotEmpty()) {
                        val saved = persistBatch(chunkResult.updates)
                        updatedCount += saved
                        processedCount += chunkResult.updates.size
                    }
                    stoppedByCancel = true
                    break
                }

                if (chunkResult.updates.isNotEmpty()) {
                    val saved = persistBatch(chunkResult.updates)
                    updatedCount += saved
                }

                val chunkSucceededIds = chunkResult.updates.keys
                val chunkFailedIds = chunk
                    .map { it.word.id }
                    .filterNot { it in chunkSucceededIds }
                failedIds.addAll(chunkFailedIds)
                processedCount += chunk.size

                _state.value = BackfillProgressState(
                    isRunning = true,
                    processedCount = processedCount,
                    updatedCount = updatedCount,
                    failedCount = failedIds.size,
                    totalRemainingAtStart = totalRemainingAtStart,
                    currentChunk = displayChunk,
                    totalChunks = totalChunks,
                    waitSeconds = null,
                    statusMessage = "Đã lưu $updatedCount/$totalRemainingAtStart từ",
                    isCompleted = false,
                    isAuthError = false,
                    failedWordIds = failedIds.toSet()
                )

                if (chunkIndex < chunks.lastIndex && interChunkDelayMs > 0L) {
                    delayFn(interChunkDelayMs)
                }
            }
        } catch (e: CancellationException) {
            _state.value = BackfillProgressState(
                isRunning = false,
                processedCount = processedCount,
                updatedCount = updatedCount,
                failedCount = failedIds.size,
                totalRemainingAtStart = totalRemainingAtStart,
                currentChunk = _state.value.currentChunk,
                totalChunks = totalChunks,
                waitSeconds = null,
                statusMessage = "Đã tạm dừng • đã lưu $updatedCount/$totalRemainingAtStart từ",
                isCompleted = false,
                isAuthError = false,
                failedWordIds = failedIds.toSet()
            )
            throw e
        }

        val finalState = when {
            fatalAuthMessage != null -> BackfillProgressState(
                isRunning = false,
                processedCount = processedCount,
                updatedCount = updatedCount,
                failedCount = failedIds.size,
                totalRemainingAtStart = totalRemainingAtStart,
                currentChunk = _state.value.currentChunk,
                totalChunks = totalChunks,
                waitSeconds = null,
                statusMessage = fatalAuthMessage,
                isCompleted = false,
                isAuthError = true,
                failedWordIds = failedIds.toSet()
            )
            stoppedByCancel -> BackfillProgressState(
                isRunning = false,
                processedCount = processedCount,
                updatedCount = updatedCount,
                failedCount = failedIds.size,
                totalRemainingAtStart = totalRemainingAtStart,
                currentChunk = _state.value.currentChunk,
                totalChunks = totalChunks,
                waitSeconds = null,
                statusMessage = "Đã tạm dừng • đã lưu $updatedCount/$totalRemainingAtStart từ",
                isCompleted = false,
                isAuthError = false,
                failedWordIds = failedIds.toSet()
            )
            failedIds.isNotEmpty() -> BackfillProgressState(
                isRunning = false,
                processedCount = processedCount,
                updatedCount = updatedCount,
                failedCount = failedIds.size,
                totalRemainingAtStart = totalRemainingAtStart,
                currentChunk = totalChunks,
                totalChunks = totalChunks,
                waitSeconds = null,
                statusMessage = "Đã cập nhật $updatedCount/$totalRemainingAtStart từ • ${failedIds.size} từ lỗi",
                isCompleted = true,
                isAuthError = false,
                failedWordIds = failedIds.toSet()
            )
            else -> BackfillProgressState(
                isRunning = false,
                processedCount = processedCount,
                updatedCount = updatedCount,
                failedCount = 0,
                totalRemainingAtStart = totalRemainingAtStart,
                currentChunk = totalChunks,
                totalChunks = totalChunks,
                waitSeconds = null,
                statusMessage = "Đã cập nhật $updatedCount/$totalRemainingAtStart từ ✓",
                isCompleted = true,
                isAuthError = false,
                failedWordIds = emptySet()
            )
        }
        _state.value = finalState
        return finalState
    }

    private data class ChunkOutcome(
        val updates: Map<Long, String>,
        val fatalAuthMessage: String? = null
    )

    private suspend fun processChunkWithSplitFallback(
        chunk: List<WordWithDetails>,
        allowSplit: Boolean,
        onWaitTick: (Int) -> Unit
    ): ChunkOutcome {
        val inputs = chunk.map { it.toBatchInput() }
        val allowedIds = chunk.mapTo(HashSet(chunk.size)) { it.word.id }

        var rateLimitAttempt = 0
        var transientAttempt = 0

        while (true) {
            if (cancelRequested.get()) {
                return ChunkOutcome(updates = emptyMap())
            }
            currentCoroutineContext().ensureActive()

            val result = fetchBatch(inputs)
            if (result.isSuccess) {
                val validUpdates = linkedMapOf<Long, String>()
                for (entry in result.getOrNull().orEmpty()) {
                    if (entry.id in allowedIds &&
                        entry.englishMeaning.isNotBlank() &&
                        entry.id !in validUpdates
                    ) {
                        validUpdates[entry.id] = entry.englishMeaning.trim()
                    }
                }
                return ChunkOutcome(updates = validUpdates)
            }

            val error = result.exceptionOrNull()
            when (error) {
                is AiBatchError.FatalAuthOrConfig -> {
                    return ChunkOutcome(
                        updates = emptyMap(),
                        fatalAuthMessage = error.message
                            .ifBlank { "API Key không hợp lệ hoặc chưa được cấu hình." }
                    )
                }
                is AiBatchError.RateLimit -> {
                    if (rateLimitAttempt >= MAX_RATE_LIMIT_RETRIES) {
                        return ChunkOutcome(updates = emptyMap())
                    }
                    val waitSec = error.retryAfterSeconds
                        ?.coerceIn(MIN_WAIT_SECONDS, MAX_WAIT_SECONDS)
                        ?: RATE_LIMIT_BACKOFF_SECONDS.getOrElse(rateLimitAttempt) { 16 }
                    rateLimitAttempt++
                    countdownWait(waitSec, onWaitTick)
                }
                else -> {
                    if (transientAttempt < MAX_TRANSIENT_RETRIES) {
                        transientAttempt++
                        val backoffMs = TRANSIENT_BACKOFF_MS.getOrElse(transientAttempt - 1) { 3_000L }
                        if (backoffMs > 0L) delayFn(backoffMs)
                    } else if (allowSplit && chunk.size > 1) {
                        // Split a stubbornly failing chunk ONCE into two halves so one bad entry
                        // does not sink the entire chunk.
                        val mid = chunk.size / 2
                        val leftOutcome = processChunkWithSplitFallback(
                            chunk = chunk.subList(0, mid),
                            allowSplit = false,
                            onWaitTick = onWaitTick
                        )
                        if (leftOutcome.fatalAuthMessage != null) {
                            return leftOutcome
                        }
                        if (cancelRequested.get()) {
                            return leftOutcome
                        }
                        val rightOutcome = processChunkWithSplitFallback(
                            chunk = chunk.subList(mid, chunk.size),
                            allowSplit = false,
                            onWaitTick = onWaitTick
                        )
                        val merged = linkedMapOf<Long, String>()
                        merged.putAll(leftOutcome.updates)
                        merged.putAll(rightOutcome.updates)
                        return ChunkOutcome(
                            updates = merged,
                            fatalAuthMessage = rightOutcome.fatalAuthMessage
                        )
                    } else {
                        return ChunkOutcome(updates = emptyMap())
                    }
                }
            }
        }
    }

    private suspend fun countdownWait(seconds: Int, onWaitTick: (Int) -> Unit) {
        val safeSeconds = seconds.coerceIn(1, MAX_WAIT_SECONDS)
        for (remaining in safeSeconds downTo 1) {
            if (cancelRequested.get()) break
            currentCoroutineContext().ensureActive()
            onWaitTick(remaining)
            delayFn(1_000L)
        }
    }

    private fun WordWithDetails.toBatchInput(): EnglishGlossBatchInput {
        val firstExample = runCatching {
            json.decodeFromString<List<BilingualExample>>(word.examplesJson)
                .firstOrNull { it.italian.isNotBlank() }
                ?.italian
                ?.trim()
                .orEmpty()
        }.getOrDefault("")

        return EnglishGlossBatchInput(
            id = word.id,
            italianWord = word.italianWord,
            vietnameseMeaning = word.meaningVi,
            partOfSpeech = word.partOfSpeech,
            contextExample = firstExample.take(120)
        )
    }

    companion object {
        const val BATCH_SIZE = 10
        const val INTER_CHUNK_DELAY_MS = 1_200L
        const val MIN_WAIT_SECONDS = 2
        const val MAX_WAIT_SECONDS = 60
        const val MAX_RATE_LIMIT_RETRIES = 4
        const val MAX_TRANSIENT_RETRIES = 2
        val RATE_LIMIT_BACKOFF_SECONDS = listOf(2, 4, 8, 16)
        val TRANSIENT_BACKOFF_MS = listOf(1_500L, 3_000L)
    }
}
