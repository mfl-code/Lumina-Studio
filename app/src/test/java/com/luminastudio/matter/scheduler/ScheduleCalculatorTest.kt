package com.luminastudio.matter.scheduler

import com.luminastudio.matter.domain.model.LightingSchedule
import com.luminastudio.matter.domain.model.Weekday
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleCalculatorTest {

    @Test
    fun disabledScheduleReturnsNullTrigger() {
        val schedule = LightingSchedule(
            id = 1,
            name = "Off",
            enabled = false,
            hour = 8,
            minute = 0,
            daysMask = Weekday.ALL_DAYS_MASK
        )
        assertNull(ScheduleCalculator.nextTriggerEpochMs(schedule))
    }

    @Test
    fun enabledScheduleFindsFutureTimestamp() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 29, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val schedule = LightingSchedule(
            id = 2,
            name = "Evening",
            enabled = true,
            hour = 21,
            minute = 30,
            daysMask = Weekday.ALL_DAYS_MASK
        )
        val next = ScheduleCalculator.nextTriggerEpochMs(schedule, now)
        assertNotNull(next)
        assertTrue(next!! > now)
    }
}
