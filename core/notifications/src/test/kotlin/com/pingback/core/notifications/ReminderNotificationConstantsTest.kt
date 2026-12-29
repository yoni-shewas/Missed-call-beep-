package com.pingback.core.notifications

import com.pingback.core.model.ReminderPriority
import com.pingback.core.model.SoundProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderNotificationConstantsTest {

    @Test
    fun channelIds_areDistinctPerProfileVibrationAndPriority() {
        val ids = mutableSetOf<String>()
        SoundProfile.entries.forEach { profile ->
            val vibs = if (profile.hasVibration) listOf(true, false) else listOf(false)
            val priorities = if (profile == SoundProfile.SILENT) {
                listOf(ReminderPriority.LOW)
            } else {
                ReminderPriority.entries
            }
            vibs.forEach { vib ->
                priorities.forEach { prio ->
                    val id = ReminderNotificationConstants.channelId(profile, vib, prio)
                    assertTrue("Duplicate channel id: $id", ids.add(id))
                }
            }
        }
        assertTrue(ids.size > SoundProfile.entries.size)
    }

    @Test
    fun silentChannel_ignoresPriorityAndVibrationSuffixes() {
        assertEquals(
            "pingback_silent_novib_v1",
            ReminderNotificationConstants.channelId(SoundProfile.SILENT, vibrationEnabled = true, priority = ReminderPriority.HIGH),
        )
        assertEquals(
            "pingback_silent_novib_v1",
            ReminderNotificationConstants.channelId(SoundProfile.SILENT, vibrationEnabled = false, priority = ReminderPriority.LOW),
        )
    }

    @Test
    fun rawResForProfile_mapsAudioTonesAndNullsSilentVibration() {
        SoundProfile.entries.forEach { profile ->
            val res = ReminderNotificationConstants.rawResForProfile(profile)
            if (profile.hasAudio) {
                assertNotNull("Missing raw res for ${profile.name}", res)
            } else {
                assertNull("Unexpected raw res for ${profile.name}", res)
            }
        }
    }

    @Test
    fun notificationId_isDeterministicAndPositive() {
        val id1 = ReminderNotificationConstants.notificationId("abc-123")
        val id2 = ReminderNotificationConstants.notificationId("abc-123")
        assertEquals(id1, id2)
        assertTrue(id1 >= 1000)
        assertTrue(ReminderNotificationConstants.notificationId("") >= 1000)
    }

    @Test
    fun alarmChannelId_isDistinctFromStandardChannelId() {
        val standard = ReminderNotificationConstants.channelId(SoundProfile.SOFT_CHIME, true, ReminderPriority.HIGH)
        val alarm = ReminderNotificationConstants.alarmChannelId(SoundProfile.SOFT_CHIME, true)
        assertTrue(alarm.startsWith("pingback_alarm_"))
        assertTrue(standard != alarm)
    }
}
