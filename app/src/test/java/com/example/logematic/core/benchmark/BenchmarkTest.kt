package com.example.logematic.core.benchmark

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import com.example.logematic.core.simulation.SequentialEngine
import com.example.logematic.core.simulation.Simulator
import com.example.logematic.data.CircuitPresets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BenchmarkTest {
    private val simulator = Simulator()

    @Test fun `standard scenarios have reproducible ids and graph sizes`() {
        val a = BenchmarkScenarios.standard()
        val b = BenchmarkScenarios.standard()
        assertEquals(a, b)
        assertEquals(listOf(50, 200, 500, 102, 80), a.map { it.circuit.components.size })
        assertEquals(listOf(45, 180, 450, 101, 60), a.map { it.circuit.wires.size })
        assertEquals(5, a.map { it.id }.distinct().size)
    }

    @Test fun `standard inverter scenarios converge and match reference outputs`() {
        for (scenario in BenchmarkScenarios.standard().filter { it.operation == BenchmarkOperation.EVALUATE }) {
            val result = simulator.evaluate(scenario.circuit)
            assertTrue(scenario.id, result.converged)
            assertEquals(result, simulator.evaluateLinearReference(scenario.circuit))
            scenario.expectedOutputs.forEach { (id, value) -> assertEquals(value, result.valueOf(id)) }
        }
    }

    @Test fun `odd inverter depth flips the source`() {
        val scenario = BenchmarkScenarios.inverterLanes(2, 3)
        assertEquals(mapOf("q_0" to false, "q_1" to true), scenario.expectedOutputs)
        val result = simulator.evaluate(scenario.circuit)
        assertTrue(result.converged)
        scenario.expectedOutputs.forEach { (id, value) -> assertEquals(value, result.valueOf(id)) }
    }

    @Test fun `T benchmark produces the same state on both methods and does not change scenario`() {
        val scenario = BenchmarkScenarios.tCounters(20)
        val initial = scenario.circuit.components.map { it.inputState }
        val engine = SequentialEngine(simulator)
        val indexed = engine.step(scenario.circuit)
        val linear = engine.step(scenario.circuit, simulator::evaluateLinearReference)
        assertEquals(indexed, linear)
        assertTrue(indexed.result.converged)
        scenario.expectedOutputs.forEach { (id, value) -> assertEquals(value, indexed.result.valueOf(id)) }
        assertEquals(initial, scenario.circuit.components.map { it.inputState })
    }

    @Test fun `both lookups preserve first wire semantics`() {
        val circuit = Circuit(components = listOf(
            Component("a", GateType.INPUT, inputState = true),
            Component("b", GateType.INPUT, inputState = false),
            Component("g", GateType.NOT),
            Component("q", GateType.OUTPUT)
        ), wires = listOf(
            Wire("first", "a", 0, "g", 0),
            Wire("second", "b", 0, "g", 0),
            Wire("out", "g", 0, "q", 0)
        ))
        val indexed = simulator.evaluate(circuit)
        assertEquals(indexed, simulator.evaluateLinearReference(circuit))
        assertEquals(false, indexed.valueOf("q"))
    }

    @Test fun `both methods give identical results on built in presets`() {
        CircuitPresets.all.forEach { preset ->
            val circuit = preset.build()
            assertEquals(preset.id, simulator.evaluate(circuit), simulator.evaluateLinearReference(circuit))
        }
    }

    @Test fun `nested custom block maintains both method semantics`() {
        val inner = Circuit(components = listOf(
            Component("x", GateType.INPUT), Component("g", GateType.NOT), Component("y", GateType.OUTPUT)
        ), wires = listOf(Wire("a", "x", 0, "g", 0), Wire("b", "g", 0, "y", 0)))
        val def = CustomGateDef("block", "NOT-block", listOf("x"), listOf("y"), inner)
        val circuit = Circuit(components = listOf(
            Component("i", GateType.INPUT, inputState = true),
            Component("c", GateType.CUSTOM, customGateId = "block", dynamicInputCount = 1, dynamicOutputCount = 1),
            Component("o", GateType.OUTPUT)
        ), wires = listOf(Wire("1", "i", 0, "c", 0), Wire("2", "c", 0, "o", 0)),
            customGates = mapOf("block" to def))
        val indexed = simulator.evaluate(circuit)
        assertTrue(indexed.converged)
        assertEquals(indexed, simulator.evaluateLinearReference(circuit))
        assertEquals(false, indexed.valueOf("o"))
    }

    @Test fun `oscillation diagnostics are the same in both variants`() {
        val circuit = Circuit(components = listOf(Component("n", GateType.NOT)),
            wires = listOf(Wire("loop", "n", 0, "n", 0)))
        val indexed = simulator.evaluate(circuit)
        assertFalse(indexed.converged)
        assertEquals(indexed, simulator.evaluateLinearReference(circuit))
    }

    @Test fun `median for even and odd counts and nearest rank p95`() {
        val even = BenchmarkStats.from((1L..20L).reversed().toList())
        assertEquals(10.5, even.medianNanos, 0.0001)
        assertEquals(19L, even.p95Nanos)
        assertEquals(1L, even.minNanos)
        assertEquals(20L, even.maxNanos)
        val odd = BenchmarkStats.from(listOf(7L, 3L, 10L))
        assertEquals(7.0, odd.medianNanos, 0.0001)
        assertEquals(10L, odd.p95Nanos)
    }

    @Test fun `warmups are excluded and execution order alternates`() = runBlocking {
        var clock = 0L
        val runner = BenchmarkRunner(nowNanos = { clock.also { clock += 50L } })
        val progress = mutableListOf<BenchmarkProgress>()
        val report = runner.run(
            scenarios = listOf(BenchmarkScenarios.inverterLanes(1, 2)),
            config = BenchmarkConfig(warmupPairs = 3, measuredPairs = 4),
            onProgress = { progress += it },
        )
        val row = report.rows.single()
        assertEquals(4, row.samples.size)
        assertEquals(listOf(false, true, false, true), row.samples.map { it.indexedFirst })
        assertTrue(row.samples.all { it.indexedNanos == 50L && it.linearNanos == 50L })
        assertEquals(1.0, requireNotNull(row.medianSpeedup), 0.001)
        assertEquals(7, progress.last().completedPairs)
        assertEquals(7, progress.last().totalPairs)
        assertEquals(3, progress.count { it.warmup })
    }

    @Test fun `incorrect reference fails the benchmark and does not return timings`() = runBlocking {
        val scenario = BenchmarkScenarios.inverterLanes(1, 2).copy(expectedOutputs = mapOf("q_0" to false))
        try {
            BenchmarkRunner().run(listOf(scenario), BenchmarkConfig(0, 1))
            fail("Invalid reference must stop the run")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("эталонной"))
        }
    }

    @Test fun `nonconvergent scenario cannot produce a speedup report`() = runBlocking {
        val circuit = Circuit(components = listOf(Component("n", GateType.NOT)),
            wires = listOf(Wire("loop", "n", 0, "n", 0)))
        val scenario = BenchmarkScenario("loop", "loop", BenchmarkOperation.EVALUATE, circuit, emptyMap())
        try {
            BenchmarkRunner().run(listOf(scenario), BenchmarkConfig(0, 1))
            fail("Unstable scenario must stop the run")
        } catch (expected: IllegalStateException) {
            assertTrue(expected.message.orEmpty().contains("не стабилизировался"))
        }
    }

    @Test fun `CSV exports raw samples with escaped metadata and order without rounding`() {
        val row = BenchmarkRow("id", "name", BenchmarkOperation.EVALUATE, 50, 45,
            listOf(BenchmarkSample(123456L, 654321L, true), BenchmarkSample(456L, 789L, false)))
        val report = BenchmarkReport(BenchmarkConfig(5, 2), listOf(row))
        val csv = report.toCsv(BenchmarkDevice("date", "ACME, Inc.", "Test \"Phone\"", "14", 34, "debuggable", "1.0"))
        assertTrue(csv.contains("\"ACME, Inc.\""))
        assertTrue(csv.contains("\"Test \"\"Phone\"\"\""))
        assertTrue(csv.contains("\"indexed\",\"123456\",\"654321\",\"true\""))
        assertTrue(csv.contains("\"linear\",\"456\",\"789\",\"true\""))
        assertEquals(3, csv.lineSequence().count { it.isNotBlank() })
    }

    @Test fun `undefined speedup is represented without dividing by zero`() {
        val row = BenchmarkRow("id", "name", BenchmarkOperation.EVALUATE, 2, 1,
            listOf(BenchmarkSample(0, 2, true)))
        assertNull(row.medianSpeedup)
    }

    @Test fun `invalid benchmark configuration is rejected`() {
        try {
            BenchmarkConfig(measuredPairs = 0)
            fail("Zero measurements must be rejected")
        } catch (_: IllegalArgumentException) {
            // Ожидаемое исключение.
        }
    }
}
