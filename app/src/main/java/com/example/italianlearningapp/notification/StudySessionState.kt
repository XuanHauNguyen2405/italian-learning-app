package com.example.italianlearningapp.notification

/**
 * Process-scoped foreground & study-session state used by alarm receivers and
 * [SrsNotificationCoordinator] to suppress due alerts and the "keng" chime while
 * the user is actively reviewing flashcards in the foreground.
 */
object StudySessionState {

    @Volatile
    private var isAppInForeground: Boolean = false

    @Volatile
    private var isStudyScreenActive: Boolean = false

    /**
     * `true` only when the app is resumed in the foreground AND the user is actively
     * inside the Study/Review screen.
     */
    val isReviewingInForeground: Boolean
        get() = isAppInForeground && isStudyScreenActive

    fun onAppResumed() {
        isAppInForeground = true
    }

    fun onAppPaused() {
        isAppInForeground = false
    }

    fun onStudyScreenEntered() {
        isStudyScreenActive = true
    }

    fun onStudyScreenExited() {
        isStudyScreenActive = false
    }

    internal fun reset() {
        isAppInForeground = false
        isStudyScreenActive = false
    }
}
