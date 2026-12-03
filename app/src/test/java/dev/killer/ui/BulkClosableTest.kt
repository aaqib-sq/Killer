package dev.killer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 17 — rollback to pre-Slice-14: bulk close (Close All / Close
 * selected) holds EVERY non-core app. System apps are bulk-closable again
 * (Slice 14's R16 exclusion is reverted); only a core-kept app never
 * closes. The Close All button count and its queue are the same `closable`
 * list, so they cannot disagree.
 */
class BulkClosableTest {

    private fun row(
        pkg: String,
        isKept: Boolean = false,
    ) = HomeApp(
        packageName = pkg,
        label = pkg,
        runningMinutes = 0,
        keepReason = if (isKept) dev.killer.engine.KeepReason.KillerItself else null,
    )

    @Test
    fun ordinaryAppIsBulkClosable() {
        assertTrue(bulkClosable(row("com.instagram.android")))
    }

    @Test
    fun systemAppIsBulkClosableAgain() {
        assertTrue(bulkClosable(row("com.google.android.gms")))
        assertTrue(bulkClosable(row("com.google.android.apps.maps")))
        assertTrue(bulkClosable(row("com.samsung.android.calendar")))
    }

    @Test
    fun keptCoreAppIsNeverBulkClosable() {
        assertFalse(bulkClosable(row("com.android.systemui", isKept = true)))
        assertFalse(bulkClosable(row("com.instagram.android", isKept = true)))
    }

    @Test
    fun closableListIsExactlyTheBulkQueue() {
        val apps = listOf(
            row("com.instagram.android"),
            row("com.google.android.gms"),
            row("com.whatsapp"),
            row("com.android.systemui", isKept = true),
        )
        assertEquals(
            listOf("com.instagram.android", "com.google.android.gms", "com.whatsapp"),
            apps.filter(::bulkClosable).map { it.packageName },
        )
    }
}
