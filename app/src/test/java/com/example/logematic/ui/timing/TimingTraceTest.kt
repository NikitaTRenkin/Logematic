package com.example.logematic.ui.timing

import org.junit.Assert.*
import org.junit.Test

class TimingTraceTest {
    @Test fun `constant level produces no transitions`() {
        assertEquals(
            List(3) { TimingInterval(true, null) },
            timingIntervals(listOf(true, true, true))
        )
    }

    @Test fun `rising and falling edges are recorded at sample boundaries`() {
        assertEquals(
            listOf(TimingInterval(false, null), TimingInterval(true, false),
                TimingInterval(true, null), TimingInterval(false, true)),
            timingIntervals(listOf(false, true, true, false))
        )
    }

    @Test fun `missing sample is unknown and does not invent an edge`() {
        assertEquals(
            listOf(TimingInterval(false, null), TimingInterval(null, null),
                TimingInterval(true, null), TimingInterval(false, true)),
            timingIntervals(listOf(false, null, true, false))
        )
    }

    @Test fun `empty history produces no intervals`() {
        assertTrue(timingIntervals(emptyList()).isEmpty())
    }
}
