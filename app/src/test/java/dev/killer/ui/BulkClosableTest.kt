package dev.killer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 14 (R16, F3) — bulk close (Close All / Close selected) can only
 * ever hold bulk-closable apps. A system app closes one by one with its X;
 * a kept app never closes. The Close All button count and its queue are the
 * same `closable` list, so they cannot disagree.
 */
class BulkClosableTest {

    private fun row(
        pkg: String,
        isKept: Boolean = false,
        isSystem: Boolean = false,
    ) = HomeApp(
        packageName = pkg,
        label = pkg,
        runningMinutes = 0,
        keepReason = if (isKept) dev.killer.engine.KeepReason.UserProtected else null,
        isSystem = isSystem,
    )

    @Test
    fun ordinaryAppIsBulkClosable() {
        assertTrue(bulkClosable(row("com.instagram.android")))
    }

    @Test
    fun systemAppIsNeverBulkClosable() {
        assertFalse(bulkClosable(row("com.google.android.gms", isSystem = true)))
        assertFalse(bulkClosable(row("com.google.android.apps.maps", isSystem = true)))
    }

    @Test
    fun keptAppIsNeverBulkClosable() {
        assertFalse(bulkClosable(row("com.instagram.android", isKept = true)))
    }

    @Test
    fun systemAndKeptIsNeverBulkClosable() {
        assertFalse(bulkClosable(row("com.google.android.gms", isKept = true, isSystem = true)))
    }

    @Test
    fun closableListIsExactlyTheBulkQueue() {
        val apps = listOf(
            row("com.instagram.android"),
            row("com.google.android.gms", isSystem = true),
            row("com.whatsapp", isKept = true),
        )
        assertEquals(
            listOf("com.instagram.android"),
            apps.filter(::bulkClosable).map { it.packageName },
        )
    }
}
