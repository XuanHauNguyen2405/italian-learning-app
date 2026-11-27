package com.example.italianlearningapp.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReminderSchedulerTest {

    @Test
    fun `computeNextTriggerMillis schedules same day when slot is in the future`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 26, 7, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val triggerMillis = ReminderScheduler.computeNextTriggerMillis(
            slot = ReminderTime(hour = 8, minute = 30),
            nowMillis = nowCal.timeInMillis
        )

        val triggerCal = Calendar.getInstance().apply { timeInMillis = triggerMillis }
        assertEquals(26, triggerCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, triggerCal.get(Calendar.MINUTE))
        assertTrue(triggerMillis > nowCal.timeInMillis)
    }

    @Test
    fun `computeNextTriggerMillis rolls over to next day when slot already passed`() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 26, 21, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val triggerMillis = ReminderScheduler.computeNextTriggerMillis(
            slot = ReminderTime(hour = 21, minute = 0),
            nowMillis = nowCal.timeInMillis
        )

        val triggerCal = Calendar.getInstance().apply { timeInMillis = triggerMillis }
        assertEquals(27, triggerCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(21, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, triggerCal.get(Calendar.MINUTE))
        assertTrue(triggerMillis > nowCal.timeInMillis)
    }

    @Test
    fun `default reminder slots match 08_30 13_00 21_00`() {
        val formatted = ReminderSettings.DEFAULT_SLOTS.map { it.format() }
        assertEquals(listOf("08:30", "13:00", "21:00"), formatted)
    }
}
