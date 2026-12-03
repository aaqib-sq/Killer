package dev.killer.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Slice 16 (C) — long toasts stay up ~4s so they can be read. */
class ToastDurationTest {

    @Test
    fun shortToastIsQuick() {
        assertEquals(2500, toastDurationMs("Kept safe."))
    }

    @Test
    fun longToastStaysFourSeconds() {
        assertEquals(
            4000,
            toastDurationMs("Shizuku permission denied — Killer will use the slower Settings way."),
        )
    }
}
