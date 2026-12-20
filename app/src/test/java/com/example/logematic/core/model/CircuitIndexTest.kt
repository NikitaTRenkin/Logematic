package com.example.logematic.core.model

import org.junit.Assert.*
import org.junit.Test

class CircuitIndexTest {
    @Test fun `lookup matches original first wire semantics`() {
        val first = Wire("first", "a", 0, "gate", 0)
        val second = Wire("second", "b", 0, "gate", 0)
        val other = Wire("other", "b", 0, "gate", 1)
        val circuit = Circuit(
            components = listOf(Component("a", GateType.INPUT), Component("gate", GateType.AND)),
            wires = listOf(first, second, other)
        )
        val index = CircuitIndex(circuit)
        assertEquals(circuit.component("a"), index.component("a"))
        assertNull(index.component("missing"))
        assertEquals(first, index.incomingWire("gate", 0))
        assertEquals(other, index.incomingWire("gate", 1))
        assertNull(index.incomingWire("gate", 2))
    }

    @Test fun `new index reflects edited circuit without changing old index`() {
        val wire = Wire("w", "a", 0, "out", 0)
        val circuit = Circuit(wires = listOf(wire))
        val before = CircuitIndex(circuit)
        val after = CircuitIndex(circuit.removeWire("w"))
        assertEquals(wire, before.incomingWire("out", 0))
        assertNull(after.incomingWire("out", 0))
    }
}
