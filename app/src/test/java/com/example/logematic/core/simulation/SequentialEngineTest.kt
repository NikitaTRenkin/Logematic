package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import org.junit.Assert.*
import org.junit.Test

class SequentialEngineTest {
    private val engine = SequentialEngine()

    private fun gate(type: GateType, data: List<Boolean>, clock: Boolean = false): Circuit {
        val inputs = data.mapIndexed { i, value ->
            Component("in$i", GateType.INPUT, inputState = value)
        }
        val hasClock = type != GateType.SR_TRIGGER
        val sources = inputs + (if (hasClock)
            listOf(Component("clk", GateType.CLOCK, inputState = clock)) else emptyList())
        return Circuit(
            components = sources + Component("q", type),
            wires = sources.mapIndexed { i, comp -> Wire("w$i", comp.id, 0, "q", i) }
        )
    }

    private fun set(circuit: Circuit, id: String, value: Boolean): Circuit =
        circuit.updateComponent(id) { it.copy(inputState = value) }

    @Test fun tTogglesOnlyOnRisingEdge() {
        var c = gate(GateType.T_TRIGGER, listOf(true))
        val observed = (1..4).map {
            val step = engine.step(c)
            c = step.circuit
            assertTrue(step.result.converged)
            step.result.valueOf("q")
        }
        assertEquals(listOf(true, true, false, false), observed)
    }

    @Test fun tWithLowTDoesNotToggle() {
        val step = engine.step(gate(GateType.T_TRIGGER, listOf(false)))
        assertEquals(true, step.result.valueOf("clk"))
        assertEquals(false, step.result.valueOf("q"))
    }

    @Test fun jkChecksSetResetHoldAndToggle() {
        for (initial in listOf(false, true)) {
            for (j in listOf(false, true)) {
                for (k in listOf(false, true)) {
                    val c = set(gate(GateType.JK_TRIGGER, listOf(j, k)), "q", initial)
                    val expected = when {
                        j && k -> !initial
                        j -> true
                        k -> false
                        else -> initial
                    }
                    val rising = engine.step(c)
                    assertEquals(expected, rising.result.valueOf("q"))
                    val falling = engine.step(rising.circuit)
                    assertEquals(expected, falling.result.valueOf("q"))
                }
            }
        }
    }

    @Test fun manualInputCanDriveRisingClock() {
        val initial = Circuit(
            components = listOf(
                Component("t", GateType.INPUT, inputState = true),
                Component("c", GateType.INPUT),
                Component("q", GateType.T_TRIGGER)
            ),
            wires = listOf(Wire("w1", "t", 0, "q", 0), Wire("w2", "c", 0, "q", 1))
        )
        val high = engine.transition(initial, set(initial, "c", true))
        assertEquals(true, high.result.valueOf("q"))
        val held = engine.transition(high.circuit, set(high.circuit, "t", false))
        assertEquals(true, held.result.valueOf("q"))
    }

    @Test fun dLatchSamplesOnHighAndHoldsOnLow() {
        val start = gate(GateType.D_TRIGGER, listOf(true))
        val rising = engine.step(start)
        assertEquals(true, rising.result.valueOf("q"))
        val changed = engine.transition(rising.circuit, set(rising.circuit, "in0", false))
        assertEquals(false, changed.result.valueOf("q"))
        val falling = engine.step(changed.circuit)
        val changedLow = engine.transition(falling.circuit, set(falling.circuit, "in0", true))
        assertEquals(false, changedLow.result.valueOf("q"))
    }

    @Test fun srLatchSetsResetsAndHolds() {
        val start = gate(GateType.SR_TRIGGER, listOf(true, false))
        val setStep = engine.evaluate(start)
        assertEquals(true, setStep.result.valueOf("q"))
        val held = engine.transition(setStep.circuit, set(setStep.circuit, "in0", false))
        assertEquals(true, held.result.valueOf("q"))
        val reset = engine.transition(held.circuit, set(held.circuit, "in1", true))
        assertEquals(false, reset.result.valueOf("q"))
    }

    @Test fun srConflictPreservesStoredQAndReportsError() {
        val c = set(gate(GateType.SR_TRIGGER, listOf(true, true)), "q", true)
        val step = engine.evaluate(c)
        assertEquals(true, step.result.valueOf("q"))
        assertFalse(step.result.converged)
        assertEquals(SimulationIssue.SR_CONFLICT, step.result.issue)
    }

    @Test fun cyclicTransparentLatchDoesNotCommitOscillatingState() {
        val c = Circuit(
            components = listOf(
                Component("clk", GateType.INPUT, inputState = true),
                Component("not", GateType.NOT),
                Component("q", GateType.D_TRIGGER)
            ),
            wires = listOf(
                Wire("w1", "q", 0, "not", 0),
                Wire("w2", "not", 0, "q", 0),
                Wire("w3", "clk", 0, "q", 1)
            )
        )
        val step = engine.evaluate(c)
        assertEquals(c, step.circuit)
        assertFalse(step.result.converged)
        assertEquals(SimulationIssue.LATCH_UNSTABLE, step.result.issue)
    }
}
