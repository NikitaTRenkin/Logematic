package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatorTest {

    private val sim = Simulator()

    // Вспомогательные методы

    private fun singleGate(type: GateType, vararg inputStates: Boolean): Circuit {
        val inputs = inputStates.mapIndexed { i, v ->
            Component("in$i", GateType.INPUT, inputState = v)
        }
        val gate = Component("gate", type)
        val wires = inputStates.indices.map { i ->
            Wire("w$i", "in$i", 0, "gate", i)
        }
        return Circuit(components = inputs + gate, wires = wires)
    }

    private fun halfAdder(a: Boolean, b: Boolean): Circuit = Circuit(
        components = listOf(
            Component("A", GateType.INPUT, inputState = a),
            Component("B", GateType.INPUT, inputState = b),
            Component("xor", GateType.XOR),
            Component("and", GateType.AND),
            Component("sum", GateType.OUTPUT),
            Component("carry", GateType.OUTPUT),
        ),
        wires = listOf(
            Wire("w1", "A", 0, "xor", 0),
            Wire("w2", "B", 0, "xor", 1),
            Wire("w3", "A", 0, "and", 0),
            Wire("w4", "B", 0, "and", 1),
            Wire("w5", "xor", 0, "sum", 0),
            Wire("w6", "and", 0, "carry", 0),
        ),
    )

    private fun fullAdder(a: Boolean, b: Boolean, cin: Boolean): Circuit = Circuit(
        components = listOf(
            Component("A", GateType.INPUT, inputState = a),
            Component("B", GateType.INPUT, inputState = b),
            Component("Cin", GateType.INPUT, inputState = cin),
            Component("fa", GateType.FULL_ADDER),
            Component("sum", GateType.OUTPUT),
            Component("cout", GateType.OUTPUT),
        ),
        wires = listOf(
            Wire("w1", "A", 0, "fa", 0),
            Wire("w2", "B", 0, "fa", 1),
            Wire("w3", "Cin", 0, "fa", 2),
            Wire("w4", "fa", 0, "sum", 0),
            Wire("w5", "fa", 1, "cout", 0),
        ),
    )

    // Базовые логические элементы

    @Test fun `input passes its own state`() {
        val c = Circuit(components = listOf(Component("a", GateType.INPUT, inputState = true)))
        val r = sim.evaluate(c)
        assertTrue(r.converged)
        assertEquals(true, r.valueOf("a"))
    }

    @Test fun `clock acts as source`() {
        val c = Circuit(components = listOf(Component("clk", GateType.CLOCK, inputState = true)))
        val r = sim.evaluate(c)
        assertTrue(r.converged)
        assertEquals(true, r.valueOf("clk"))
    }

    @Test fun `AND truth table`() {
        assertEquals(false, sim.evaluate(singleGate(GateType.AND, false, false)).valueOf("gate"))
        assertEquals(false, sim.evaluate(singleGate(GateType.AND, false, true)).valueOf("gate"))
        assertEquals(false, sim.evaluate(singleGate(GateType.AND, true, false)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.AND, true, true)).valueOf("gate"))
    }

    @Test fun `OR truth table`() {
        assertEquals(false, sim.evaluate(singleGate(GateType.OR, false, false)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.OR, false, true)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.OR, true, false)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.OR, true, true)).valueOf("gate"))
    }

    @Test fun `NOT inverts input`() {
        assertEquals(false, sim.evaluate(singleGate(GateType.NOT, true)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.NOT, false)).valueOf("gate"))
    }

    @Test fun `XOR and XNOR`() {
        assertEquals(false, sim.evaluate(singleGate(GateType.XOR, true, true)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.XOR, false, true)).valueOf("gate"))
        assertEquals(true,  sim.evaluate(singleGate(GateType.XNOR, true, true)).valueOf("gate"))
        assertEquals(false, sim.evaluate(singleGate(GateType.XNOR, false, true)).valueOf("gate"))
    }

    @Test fun `missing input wire defaults to false`() {
        val c = Circuit(components = listOf(Component("and", GateType.AND)))
        val r = sim.evaluate(c)
        assertTrue(r.converged)
        assertEquals(false, r.valueOf("and"))
    }

    // Полусумматор

    @Test fun `half adder 00`() {
        val r = sim.evaluate(halfAdder(false, false))
        assertTrue(r.converged)
        assertEquals(false, r.valueOf("sum"))
        assertEquals(false, r.valueOf("carry"))
    }

    @Test fun `half adder 01`() {
        val r = sim.evaluate(halfAdder(false, true))
        assertEquals(true, r.valueOf("sum"))
        assertEquals(false, r.valueOf("carry"))
    }

    @Test fun `half adder 10`() {
        val r = sim.evaluate(halfAdder(true, false))
        assertEquals(true, r.valueOf("sum"))
        assertEquals(false, r.valueOf("carry"))
    }

    @Test fun `half adder 11`() {
        val r = sim.evaluate(halfAdder(true, true))
        assertEquals(false, r.valueOf("sum"))
        assertEquals(true, r.valueOf("carry"))
    }

    // Полный сумматор

    @Test fun `full adder 1 plus 1 plus 1 gives sum 1 carry 1`() {
        val r = sim.evaluate(fullAdder(true, true, true))
        assertEquals(true, r.valueOf("sum"))
        assertEquals(true, r.valueOf("cout"))
    }

    @Test fun `full adder 1 plus 0 plus 0 gives sum 1 carry 0`() {
        val r = sim.evaluate(fullAdder(true, false, false))
        assertEquals(true, r.valueOf("sum"))
        assertEquals(false, r.valueOf("cout"))
    }

    @Test fun `full adder 1 plus 1 plus 0 gives sum 0 carry 1`() {
        val r = sim.evaluate(fullAdder(true, true, false))
        assertEquals(false, r.valueOf("sum"))
        assertEquals(true, r.valueOf("cout"))
    }

    // Мультиплексор

    @Test fun `mux selects input based on sel`() {
        fun mux(sel: Boolean): Boolean {
            val c = Circuit(
                components = listOf(
                    Component("a", GateType.INPUT, inputState = true),
                    Component("b", GateType.INPUT, inputState = false),
                    Component("sel", GateType.INPUT, inputState = sel),
                    Component("m", GateType.MUX),
                ),
                wires = listOf(
                    Wire("w1", "a", 0, "m", 0),
                    Wire("w2", "b", 0, "m", 1),
                    Wire("w3", "sel", 0, "m", 2),
                )
            )
            return sim.evaluate(c).valueOf("m")!!
        }
        assertEquals(true, mux(false))   // При нулевом сигнале выбора используется первый вход (истина).
        assertEquals(false, mux(true))   // При единичном сигнале выбора используется второй вход (ложь).
    }

    // Чтение сохраненного состояния триггеров при вычислении.

    @Test fun `trigger output reflects stored state`() {
        val c = Circuit(
            components = listOf(Component("t", GateType.D_TRIGGER, inputState = true))
        )
        assertEquals(true, sim.evaluate(c).valueOf("t"))
    }

    // Вложенные пользовательские блоки

    @Test fun `custom block evaluates internal circuit`() {
        // Внутренняя схема с инвертором.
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
        val outer = Circuit(
            components = listOf(
                Component("src", GateType.INPUT, inputState = true),
                Component(
                    "blk",
                    GateType.CUSTOM,
                    customGateId = "def1",
                    dynamicInputCount = 1,
                    dynamicOutputCount = 1
                ),
                Component("out", GateType.OUTPUT),
            ),
            wires = listOf(
                Wire("w1", "src", 0, "blk", 0),
                Wire("w2", "blk", 0, "out", 0),
            ),
            customGates = mapOf("def1" to def)
        )

        val r = sim.evaluate(outer)
        assertEquals(false, r.valueOf("out")) // Инверсия истинного значения дает ложное.
    }

    // Обратные связи

    @Test fun `stable self-loop converges`() {
        val c = Circuit(
            components = listOf(
                Component("in", GateType.INPUT, inputState = true),
                Component("and", GateType.AND),
            ),
            wires = listOf(
                Wire("w1", "in", 0, "and", 0),
                Wire("w2", "and", 0, "and", 1),
            ),
        )
        val r = sim.evaluate(c)
        assertTrue(r.converged)
        assertEquals(false, r.valueOf("and"))
    }

    @Test fun `NOT cycle does not converge`() {
        val c = Circuit(
            components = listOf(
                Component("not1", GateType.NOT),
                Component("not2", GateType.NOT),
            ),
            wires = listOf(
                Wire("w1", "not1", 0, "not2", 0),
                Wire("w2", "not2", 0, "not1", 0),
            ),
        )
        val r = sim.evaluate(c)
        assertFalse(r.converged)
    }

    @Test fun `empty circuit converges immediately`() {
        val r = sim.evaluate(Circuit())
        assertTrue(r.converged)
        assertTrue(r.states.isEmpty())
    }
    @Test fun `long NOT chain converges with correct parity`() {
        val source = Component("source", GateType.INPUT, inputState = true)
        val gates = (1..100).map { Component("g$it", GateType.NOT) }
        val sink = Component("sink", GateType.OUTPUT)
        val nodes = listOf(source) + gates + sink
        val wires = nodes.zipWithNext().mapIndexed { i, (from, to) ->
            Wire("w$i", from.id, 0, to.id, 0)
        }
        val result = sim.evaluate(Circuit(components = nodes, wires = wires))
        assertTrue(result.converged)
        assertEquals(true, result.valueOf("sink"))
    }

    @Test fun `multiple incoming wires keep first wire precedence`() {
        val circuit = Circuit(
            components = listOf(
                Component("high", GateType.INPUT, inputState = true),
                Component("low", GateType.INPUT),
                Component("out", GateType.OUTPUT)
            ),
            wires = listOf(
                Wire("first", "high", 0, "out", 0),
                Wire("second", "low", 0, "out", 0)
            )
        )
        assertEquals(true, sim.evaluate(circuit).valueOf("out"))
    }
}