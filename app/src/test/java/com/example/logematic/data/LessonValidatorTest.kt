package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import org.junit.Assert.*
import org.junit.Test

class LessonValidatorTest {
    private fun lesson(id: String) = requireNotNull(Lessons.byId(id))
    private fun example(id: String) = requireNotNull(lesson(id).exampleBuilder).invoke()
    private fun validate(id: String, circuit: Circuit) = lesson(id).validator(circuit)

    @Test fun `all ten lessons have unique ids and hints`() {
        assertEquals(10, Lessons.all.size)
        assertEquals(10, Lessons.all.map { it.id }.distinct().size)
        assertTrue(Lessons.all.all { it.steps.isNotEmpty() && it.exampleBuilder != null })
    }

    @Test fun `all examples pass actual tests with complete result rows`() {
        val totals = mapOf("basics" to 2, "and" to 4, "not" to 2, "half_adder" to 4,
            "d_latch" to 8, "t_counter" to 11, "mux" to 8,
            "full_adder" to 8, "nand_xor" to 4, "jk_trigger" to 17)
        Lessons.all.forEach { lesson ->
            val result = lesson.validator(example(lesson.id))
            assertTrue("${lesson.id}: ${result.message}", result is LessonCheckResult.Success)
            assertEquals(totals.getValue(lesson.id), result.cases.size)
            assertTrue(result.cases.all { it.passed && it.expected == it.actual })
        }
    }

    @Test fun `blank practice circuit does not pass any lesson`() {
        Lessons.all.forEach {
            assertTrue(it.id, it.validator(Circuit()) is LessonCheckResult.Failure)
        }
    }

    @Test fun `basic lesson requires direct connection not merely a path`() {
        val circuit = example("basics")
        val changed = circuit.copy(
            components = circuit.components + Component("not1", GateType.NOT),
            wires = listOf(Wire("a", "in", 0, "not1", 0), Wire("b", "not1", 0, "out", 0))
        )
        assertTrue(validate("basics", changed) is LessonCheckResult.Failure)
    }

    @Test fun `AND checks all combinations and identifies failed vector`() {
        val circuit = example("and")
        val changed = circuit.copy(wires = circuit.wires.map {
            if (it.id == "w2") it.copy(fromComponentId = "a") else it
        })
        val result = validate("and", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertEquals(4, result.cases.size)
        assertEquals(3, result.cases.count { it.passed })
        val fail = result.cases.single { !it.passed }
        assertEquals("A=1, B=0", fail.scenario)
        assertEquals("Q=0", fail.expected)
        assertEquals("Q=1", fail.actual)
    }

    @Test fun `extra source cannot silently escape combinations`() {
        val circuit = example("and")
        val result = validate("and", circuit.copy(components = circuit.components + Component("more", GateType.INPUT)))
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.cases.isEmpty())
    }

    @Test fun `NOT without correct logic shows failure for both rows`() {
        val circuit = example("not")
        val changed = circuit.copy(wires = listOf(Wire("direct", "a", 0, "q", 0)))
        val result = validate("not", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertEquals(2, result.cases.size)
        assertFalse(result.cases.any { it.passed })
    }

    @Test fun `structural conflict is not accepted even if first driver gives correct result`() {
        val circuit = example("and")
        val changed = circuit.copy(wires = circuit.wires + Wire("conflict", "b", 0, "and1", 0))
        val result = validate("and", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("несколько проводов"))
        assertTrue(result.cases.isEmpty())
    }

    @Test fun `half adder labels choose correct output independent of component order`() {
        val circuit = example("half_adder")
        val result = validate("half_adder", circuit.copy(components = circuit.components.reversed()))
        assertTrue(result is LessonCheckResult.Success)
        assertEquals("Sum=1, Carry=0", result.cases[1].actual)
    }

    @Test fun `swapped sum and carry fail rather than being accepted as anonymous outputs`() {
        val circuit = example("half_adder")
        val changed = circuit.copy(components = circuit.components.map {
            when (it.id) {
                "sum" -> it.copy(label = "Carry")
                "carry" -> it.copy(label = "Sum")
                else -> it
            }
        })
        val result = validate("half_adder", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertEquals(4, result.cases.size)
        assertEquals(1, result.cases.count { it.passed })
    }

    @Test fun `named output errors explain how to rename ports`() {
        val circuit = example("full_adder")
        val changed = circuit.copy(components = circuit.components.map {
            if (it.type == GateType.OUTPUT) it.copy(label = "Output") else it
        })
        val result = validate("full_adder", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("Sum, Cout"))
    }

    @Test fun `role names are case insensitive and trim whitespace`() {
        val circuit = example("mux")
        val changed = circuit.copy(components = circuit.components.map {
            it.copy(label = " ${it.label.lowercase()} ")
        }.reversed())
        val result = validate("mux", changed)
        assertTrue(result is LessonCheckResult.Success)
        assertEquals("A=0, B=0, Sel=0", result.cases.first().scenario)
        assertEquals("A=1, B=1, Sel=1", result.cases.last().scenario)
    }

    @Test fun `swapped mux data connections are detected`() {
        val circuit = example("mux")
        val changed = circuit.copy(wires = circuit.wires.map {
            when (it.id) {
                "w1" -> it.copy(toInputIndex = 1)
                "w2" -> it.copy(toInputIndex = 0)
                else -> it
            }
        })
        val result = validate("mux", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertEquals(8, result.cases.size)
        assertEquals(4, result.cases.count { it.passed })
    }

    @Test fun `full adder accepts equivalent integrated gate solution`() {
        val circuit = Circuit(components = listOf(
            Component("a", GateType.INPUT, label = "A"),
            Component("b", GateType.INPUT, label = "B"),
            Component("c", GateType.INPUT, label = "Cin"),
            Component("f", GateType.FULL_ADDER),
            Component("s", GateType.OUTPUT, label = "Sum"),
            Component("o", GateType.OUTPUT, label = "Cout"),
        ), wires = listOf(
            Wire("1", "a", 0, "f", 0), Wire("2", "b", 0, "f", 1),
            Wire("3", "c", 0, "f", 2), Wire("4", "f", 0, "s", 0), Wire("5", "f", 1, "o", 0),
        ))
        val result = validate("full_adder", circuit)
        assertTrue(result is LessonCheckResult.Success)
        assertEquals(8, result.cases.size)
    }

    @Test fun `NAND exercise rejects other gate types even if XOR is correct`() {
        val circuit = Circuit(components = listOf(
            Component("a", GateType.INPUT), Component("b", GateType.INPUT),
            Component("xor", GateType.XOR), Component("q", GateType.OUTPUT),
            Component("unused", GateType.NAND)
        ), wires = listOf(Wire("a", "a", 0, "xor", 0), Wire("b", "b", 0, "xor", 1),
            Wire("q", "xor", 0, "q", 0)))
        val result = validate("nand_xor", circuit)
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("NAND"))
    }

    @Test fun `combination lesson rejects hidden state in a custom block`() {
        val circuit = example("and")
        val inner = Circuit(components = listOf(
            Component("x", GateType.INPUT), Component("latch", GateType.D_TRIGGER),
            Component("y", GateType.OUTPUT)
        ), wires = listOf(Wire("1", "x", 0, "latch", 0), Wire("2", "latch", 0, "y", 0)))
        val definition = CustomGateDef("mem", "Memory", listOf("x"), listOf("y"), inner)
        val block = Component("block", GateType.CUSTOM, customGateId = "mem", dynamicInputCount = 1,
            dynamicOutputCount = 1)
        val result = validate("and", circuit.copy(components = circuit.components + block,
            customGates = mapOf("mem" to definition)))
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("комбинационных"))
    }

    @Test fun `malformed nested graph is rejected before simulation`() {
        val circuit = example("and")
        val inner = Circuit(components = listOf(Component("x", GateType.INPUT), Component("y", GateType.OUTPUT)),
            wires = listOf(Wire("bad", "nonexistent", 0, "y", 0)))
        val block = Component("block", GateType.CUSTOM, customGateId = "broken", dynamicInputCount = 1,
            dynamicOutputCount = 1)
        val definition = CustomGateDef("broken", "Block", listOf("x"), listOf("y"), inner)
        val result = validate("and", circuit.copy(components = circuit.components + block,
            customGates = mapOf("broken" to definition)))
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("отсутствующим"))
    }

    @Test fun `D latch detects missing Q output wire that the old validator accepted`() {
        val circuit = example("d_latch")
        val changed = circuit.copy(wires = circuit.wires.filter { it.toComponentId != "q" })
        val result = validate("d_latch", changed)
        assertTrue(result is LessonCheckResult.Failure)
        assertTrue(result.message.contains("Выходом Q"))
    }

    @Test fun `D latch tests hold while clock is low and track while high`() {
        val result = validate("d_latch", example("d_latch"))
        assertEquals(listOf("Q=0","Q=0","Q=1","Q=0","Q=1","Q=1","Q=1","Q=0"),
            result.cases.map { it.actual })
    }

    @Test fun `T trigger rejects swapped clock and data ports`() {
        val circuit = example("t_counter")
        val changed = circuit.copy(wires = circuit.wires.map {
            if (it.toComponentId == "tt") it.copy(toInputIndex = 1 - it.toInputIndex) else it
        })
        assertTrue(validate("t_counter", changed) is LessonCheckResult.Failure)
    }

    @Test fun `T trigger checks both toggling and holding without changing real state`() {
        val circuit = example("t_counter").let { original ->
            original.copy(components = original.components.map { it.copy(inputState = true) })
        }
        val before = circuit.components.map { it.inputState }
        val result = validate("t_counter", circuit)
        assertTrue(result is LessonCheckResult.Success)
        assertEquals(listOf("Q=0","Q=0","Q=1","Q=1","Q=0","Q=0","Q=1","Q=1","Q=1","Q=1","Q=1"),
            result.cases.map { it.actual })
        assertEquals(before, circuit.components.map { it.inputState })
    }

    @Test fun `JK rejects miswired J and K despite having all components`() {
        val circuit = example("jk_trigger")
        val changed = circuit.copy(wires = circuit.wires.map {
            if (it.toComponentId == "jk1" && it.toInputIndex in 0..1)
                it.copy(toInputIndex = 1 - it.toInputIndex) else it
        })
        assertTrue(validate("jk_trigger", changed) is LessonCheckResult.Failure)
    }

    @Test fun `JK verifies all four data modes and data changes at high clock`() {
        val result = validate("jk_trigger", example("jk_trigger"))
        assertTrue(result is LessonCheckResult.Success)
        assertEquals(listOf("Q=0","Q=0","Q=0","Q=0","Q=1","Q=1","Q=1","Q=1","Q=1",
            "Q=1","Q=0","Q=0","Q=0","Q=1","Q=1","Q=0","Q=0"), result.cases.map { it.actual })
    }

    @Test fun `snapshot ignores geometry and signal values but not wiring and labels`() {
        val circuit = example("and")
        val moved = circuit.copy(name = "Renamed scheme", components = circuit.components.map {
            it.copy(x = it.x + 123f, y = 22f, rotation = 90, inputState = !it.inputState)
        })
        assertEquals(circuit.lessonSnapshot(), moved.lessonSnapshot())
        assertNotEquals(circuit.lessonSnapshot(), circuit.copy(wires = circuit.wires.dropLast(1)).lessonSnapshot())
        assertNotEquals(circuit.lessonSnapshot(), circuit.copy(components = circuit.components.map {
            if (it.id == "a") it.copy(label = "Other") else it
        }).lessonSnapshot())
    }
}
