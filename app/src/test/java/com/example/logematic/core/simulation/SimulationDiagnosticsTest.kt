package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import org.junit.Assert.*
import org.junit.Test

class SimulationDiagnosticsTest {
    private val sim = Simulator()

    @Test fun periodTwoOscillationDetectedEarly() {
        val c = Circuit(
            components = listOf(Component("not", GateType.NOT)),
            wires = listOf(Wire("w", "not", 0, "not", 0))
        )
        val result = sim.evaluate(c)
        assertFalse(result.converged)
        assertEquals(SimulationIssue.OSCILLATION, result.issue)
        assertEquals(2, result.iterations)
    }

    @Test fun nestedOscillationPropagatesToParent() {
        val inner = Circuit(
            components = listOf(Component("n", GateType.NOT), Component("out", GateType.OUTPUT)),
            wires = listOf(Wire("loop", "n", 0, "n", 0), Wire("out", "n", 0, "out", 0))
        )
        val def = CustomGateDef("def", "loop", emptyList(), listOf("out"), inner)
        val outer = Circuit(
            components = listOf(Component("block", GateType.CUSTOM,
                customGateId = "def", dynamicInputCount = 0, dynamicOutputCount = 1)),
            customGates = mapOf("def" to def)
        )
        val result = sim.evaluate(outer)
        assertFalse(result.converged)
        assertEquals(SimulationIssue.OSCILLATION, result.issue)
    }

    @Test fun missingCustomDefinitionIsReported() {
        val c = Circuit(components = listOf(Component("x", GateType.CUSTOM,
            customGateId = "missing", dynamicInputCount = 1, dynamicOutputCount = 2)))
        val result = sim.evaluate(c)
        assertFalse(result.converged)
        assertEquals(SimulationIssue.INVALID_CUSTOM_BLOCK, result.issue)
        assertEquals(2, result.stateOf("x")?.outputValues?.size)
    }

    @Test fun truthTableRejectsSequentialAndMissingOutputs() {
        val c = Circuit(components = listOf(Component("a", GateType.INPUT), Component("out", GateType.OUTPUT)))
        assertTrue(TruthTableGenerator.analyze(c, sim) is TruthTableResult.Success)
        assertTrue(TruthTableGenerator.analyze(c.addComponent(Component("clk", GateType.CLOCK)), sim) is TruthTableResult.Failure)
        assertTrue(TruthTableGenerator.analyze(c.removeComponent("out"), sim) is TruthTableResult.Failure)
    }

    @Test fun truthTableRejectsUnstableCircuit() {
        val c = Circuit(
            components = listOf(Component("a", GateType.INPUT), Component("n", GateType.NOT), Component("out", GateType.OUTPUT)),
            wires = listOf(Wire("loop", "n", 0, "n", 0), Wire("out", "n", 0, "out", 0))
        )
        assertTrue(TruthTableGenerator.analyze(c, sim) is TruthTableResult.Failure)
    }
}
