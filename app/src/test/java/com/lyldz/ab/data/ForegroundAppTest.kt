package com.lyldz.ab.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ForegroundAppTest {
    private fun fg(p: String) = UsageEventRecord(p, 1)
    private fun bg(p: String) = UsageEventRecord(p, 2)

    @Test fun latestForegroundEventWins() {
        assertEquals("com.waze", resolveForeground(listOf(fg("com.a.a"), bg("com.a.a"), fg("com.waze"))))
        assertEquals("com.b.b", resolveForeground(listOf(fg("com.waze"), fg("com.b.b"), bg("com.waze"))))
    }

    @Test fun stoppingAnotherActivityOfTheSameAppKeepsItInForeground() {
        val a = UsageEventRecord("com.waze", 1, "A")
        val b = UsageEventRecord("com.waze", 1, "B")
        assertEquals("com.waze", resolveForeground(listOf(a, b, UsageEventRecord("com.waze", 23, "A"))))
        assertNull(resolveForeground(listOf(a, b, UsageEventRecord("com.waze", 23, "B"))))
    }

    @Test fun noForegroundWhenLastAppWentToBackgroundOrNoEvents() {
        assertNull(resolveForeground(emptyList()))
        assertNull(resolveForeground(listOf(fg("com.a.a"), bg("com.a.a"))))
        assertNull(resolveForeground(listOf(fg("com.a.a"), UsageEventRecord("com.a.a", 23))))
    }

    @Test fun withoutUsageAccessCurrentPackageIsNullAndDoesNotCrash() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(ctx).denyPermissions(android.Manifest.permission.PACKAGE_USAGE_STATS)
        val app = UsageStatsForegroundApp(ctx)
        assertNull(app.currentPackage(System.currentTimeMillis()))
    }
}
