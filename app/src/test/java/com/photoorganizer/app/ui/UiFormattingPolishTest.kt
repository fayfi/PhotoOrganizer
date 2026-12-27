package com.photoorganizer.app.ui

import com.photoorganizer.app.ui.components.formatFriendlyCaptureTime
import com.photoorganizer.app.ui.screens.formatCleanupTotalSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UiFormattingPolishTest {

    @Test
    fun formatsCleanupTotalSizeInKbBelowOneMbAndMbAtOrAboveOneMb() {
        assertEquals("0 KB", formatCleanupTotalSize(0L))
        assertEquals("1 KB", formatCleanupTotalSize(512L))
        assertEquals("47 KB", formatCleanupTotalSize(47L * 1024L))
        assertEquals("512 KB", formatCleanupTotalSize(512L * 1024L))
        assertEquals("1.0 MB", formatCleanupTotalSize(1024L * 1024L))
        assertEquals("3.5 MB", formatCleanupTotalSize((3.5 * 1024 * 1024).toLong()))
        assertFalse(formatCleanupTotalSize(47L * 1024L).contains("0.0 MB"))
    }

    @Test
    fun formatsFriendlyCaptureTimeWithoutRawFilenameClutter() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 27, 18, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 15)
        }
        val yesterday = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 5)
        }
        val earlierSameYear = (now.clone() as Calendar).apply {
            set(Calendar.MONTH, Calendar.OCTOBER)
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 20)
        }
        val lastYear = (now.clone() as Calendar).apply {
            set(Calendar.YEAR, 2025)
            set(Calendar.MONTH, Calendar.MAY)
            set(Calendar.DAY_OF_MONTH, 3)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
        }

        assertEquals("今天 17:15", formatFriendlyCaptureTime(today.timeInMillis, now.timeInMillis))
        assertEquals("昨天 09:05", formatFriendlyCaptureTime(yesterday.timeInMillis, now.timeInMillis))
        assertEquals("10-12 14:20", formatFriendlyCaptureTime(earlierSameYear.timeInMillis, now.timeInMillis))
        assertEquals("2025-05-03 08:00", formatFriendlyCaptureTime(lastYear.timeInMillis, now.timeInMillis))
        assertTrue(formatFriendlyCaptureTime(0L, now.timeInMillis).isNotBlank())
    }
}
