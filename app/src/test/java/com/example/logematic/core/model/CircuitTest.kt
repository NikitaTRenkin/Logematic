package com.example.logematic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CircuitTest {

    private fun input(id: String = "in1") =
        Component(id = id, type = GateType.INPUT, label = "A")

    private fun and(id: String = "and1") =
        Component(id = id, type = GateType.AND)

    @Test
    fun `addComponent appends component`() {
        val circuit = Circuit()
        val updated = circuit.addComponent(input())
        assertEquals(1, updated.components.size)
        assertEquals("in1", updated.components[0].id)
    }

    @Test
    fun `updateComponent changes only target`() {
        val circuit = Circuit().addComponent(input()).addComponent(and())
        val updated = circuit.updateComponent("in1") { it.copy(inputState = true) }
        assertTrue(updated.component("in1")!!.inputState)
        assertEquals(false, updated.component("and1")!!.inputState)
    }

    @Test
    fun `removeComponent also removes related wires`() {
        val wire1 = Wire("w1", "in1", 0, "and1", 0)
        val wire2 = Wire("w2", "and1", 0, "out1", 0)
        val circuit = Circuit(
            components = listOf(
                input("in1"),
                and("and1"),
                Component("out1", GateType.OUTPUT)
            ),
            wires = listOf(wire1, wire2),
        )

        val updated = circuit.removeComponent("and1")

        assertEquals(2, updated.components.size)
        assertTrue(updated.wires.isEmpty())
    }

    @Test
    fun `wiresInto returns wires connected to given input`() {
        val circuit = Circuit(
            components = listOf(input("in1"), input("in2"), and("and1")),
            wires = listOf(
                Wire("w1", "in1", 0, "and1", 0),
                Wire("w2", "in2", 0, "and1", 1),
            ),
        )
        assertEquals(1, circuit.wiresInto("and1", 0).size)
        assertEquals("in1", circuit.wiresInto("and1", 0).first().fromComponentId)
    }

    @Test
    fun `wireFrom returns null when no outgoing wire`() {
        val circuit = Circuit().addComponent(and())
        assertNull(circuit.wireFrom("and1"))
    }

    @Test
    fun `port counts match gate type`() {
        assertEquals(2, Component("x", GateType.AND).inputPortCount)
        assertEquals(1, Component("x", GateType.AND).outputPortCount)
        assertEquals(0, Component("x", GateType.INPUT).inputPortCount)
        assertEquals(0, Component("x", GateType.OUTPUT).outputPortCount)
        assertEquals(3, Component("x", GateType.FULL_ADDER).inputPortCount)
        assertEquals(2, Component("x", GateType.FULL_ADDER).outputPortCount)
        assertEquals(3, Component("x", GateType.JK_TRIGGER).inputPortCount)
        assertEquals(2, Component("x", GateType.T_TRIGGER).inputPortCount)
    }

    @Test
    fun `dynamic ports override type defaults`() {
        val custom = Component(
            id = "blk",
            type = GateType.CUSTOM,
            dynamicInputCount = 4,
            dynamicOutputCount = 2
        )
        assertEquals(4, custom.inputPortCount)
        assertEquals(2, custom.outputPortCount)
    }
}