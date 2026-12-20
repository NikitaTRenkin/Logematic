package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import org.junit.Assert.assertEquals
import org.junit.Test

class CircuitJsonTest {

    @Test
    fun `round trip preserves basic fields`() {
        val original = Circuit(
            name = "Half-adder",
            components = listOf(
                Component("in1", GateType.INPUT, 10f, 20f, "A", inputState = true),
                Component("in2", GateType.INPUT, 10f, 80f, "B"),
                Component("xor", GateType.XOR, 100f, 50f, "Sum"),
                Component("and", GateType.AND, 100f, 120f, "Carry"),
            ),
            wires = listOf(
                Wire("w1", "in1", 0, "xor", 0),
                Wire("w2", "in2", 0, "xor", 1),
                Wire("w3", "in1", 0, "and", 0),
                Wire("w4", "in2", 0, "and", 1),
            ),
        )

        val encoded = CircuitJson.encode(original)
        val decoded = CircuitJson.decode(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun `round trip preserves rotation and dynamic ports`() {
        val original = Circuit(
            components = listOf(
                Component(
                    id = "blk",
                    type = GateType.CUSTOM,
                    x = 24f,
                    y = 48f,
                    label = "MyBlock",
                    rotation = 90,
                    customGateId = "def1",
                    dynamicInputCount = 3,
                    dynamicOutputCount = 2
                )
            )
        )

        val decoded = CircuitJson.decode(CircuitJson.encode(original))
        val blk = decoded.component("blk")!!
        assertEquals(90, blk.rotation)
        assertEquals(3, blk.dynamicInputCount)
        assertEquals(2, blk.dynamicOutputCount)
        assertEquals("def1", blk.customGateId)
    }

    @Test
    fun `round trip preserves custom gates`() {
        val inner = Circuit(
            components = listOf(
                Component("i", GateType.INPUT),
                Component("n", GateType.NOT),
                Component("o", GateType.OUTPUT),
            ),
            wires = listOf(
                Wire("w1", "i", 0, "n", 0),
                Wire("w2", "n", 0, "o", 0),
            )
        )
        val def = CustomGateDef(
            id = "def1",
            name = "NOT-Block",
            inputIds = listOf("i"),
            outputIds = listOf("o"),
            internalCircuit = inner
        )
        val original = Circuit(
            components = listOf(
                Component(
                    id = "blk",
                    type = GateType.CUSTOM,
                    customGateId = "def1",
                    dynamicInputCount = 1,
                    dynamicOutputCount = 1
                )
            ),
            customGates = mapOf("def1" to def)
        )

        val decoded = CircuitJson.decode(CircuitJson.encode(original))
        assertEquals(1, decoded.customGates.size)
        val d = decoded.customGates["def1"]!!
        assertEquals("NOT-Block", d.name)
        assertEquals(listOf("i"), d.inputIds)
        assertEquals(listOf("o"), d.outputIds)
        assertEquals(3, d.internalCircuit.components.size)
    }

    @Test
    fun `unknown keys are ignored`() {
        val withExtra = """
            {
              "id": "abc",
              "name": "test",
              "components": [],
              "wires": [],
              "futureField": 42
            }
        """.trimIndent()

        val decoded = CircuitJson.decode(withExtra)
        assertEquals("abc", decoded.id)
        assertEquals("test", decoded.name)
    }
}