package com.example.logematic.core.diagnostics

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import com.example.logematic.data.CircuitPresets
import org.junit.Assert.*
import org.junit.Test

class CircuitDiagnosticsTest {
    private fun c(id: String, type: GateType) = Component(id, type, label = id)
    private fun w(id: String, from: String, to: String, input: Int = 0, output: Int = 0) =
        Wire(id, from, output, to, input)
    private fun report(components: List<Component>, wires: List<Wire> = emptyList()) =
        CircuitDiagnostics.analyze(Circuit(components = components, wires = wires))
    private fun List<CircuitDiagnostic>.forCode(code: DiagnosticCode) = filter { it.code == code }

    @Test fun `empty circuit is a warning not a clean report`() {
        val result = report(emptyList())
        assertEquals(1, result.size)
        assertEquals(DiagnosticCode.EMPTY_CIRCUIT, result.single().code)
        assertEquals(DiagnosticSeverity.WARNING, result.single().severity)
    }

    @Test fun `all built in example circuits are structurally clean`() {
        for (preset in CircuitPresets.all) {
            val result = CircuitDiagnostics.analyze(preset.build())
            assertTrue("${preset.id}: $result", result.isEmpty())
        }
    }

    @Test fun `unconnected input reports component and port`() {
        val result = report(listOf(c("A", GateType.INPUT), c("G", GateType.AND), c("Q", GateType.OUTPUT)),
            listOf(w("1", "A", "G"), w("2", "G", "Q")))
        val issue = result.forCode(DiagnosticCode.UNCONNECTED_INPUTS).single()
        assertEquals(setOf("G"), issue.componentIds)
        assertTrue(issue.detail.contains("№2"))
        assertEquals(DiagnosticSeverity.WARNING, issue.severity)
    }

    @Test fun `unconnected clock names the clock port`() {
        val result = report(listOf(c("T", GateType.INPUT), c("FF", GateType.T_TRIGGER), c("Q", GateType.OUTPUT)),
            listOf(w("1", "T", "FF"), w("2", "FF", "Q")))
        val issue = result.forCode(DiagnosticCode.UNCONNECTED_INPUTS).single()
        assertTrue(issue.detail.contains("C"))
        assertEquals(setOf("FF"), issue.componentIds)
    }

    @Test fun `isolated component is highlighted`() {
        val result = report(listOf(c("free", GateType.INPUT)))
        assertEquals(setOf("free"), result.forCode(DiagnosticCode.ISOLATED_COMPONENT).single().componentIds)
    }

    @Test fun `unused gate output is a warning but unused secondary output is allowed`() {
        val result = report(
            listOf(c("A", GateType.INPUT), c("B", GateType.INPUT),
                c("H", GateType.HALF_ADDER), c("Q", GateType.OUTPUT), c("N", GateType.NOT)),
            listOf(w("1", "A", "H"), w("2", "B", "H", 1), w("3", "H", "Q"), w("4", "A", "N"))
        )
        assertEquals(setOf("N"), result.forCode(DiagnosticCode.UNUSED_OUTPUTS).single().componentIds)
    }

    @Test fun `wire with missing endpoint does not count as a valid connection`() {
        val result = report(listOf(c("Q", GateType.OUTPUT)), listOf(w("bad", "missing", "Q")))
        val error = result.forCode(DiagnosticCode.MISSING_ENDPOINT).single()
        assertEquals(DiagnosticSeverity.ERROR, error.severity)
        assertEquals(setOf("Q"), error.componentIds)
        assertEquals(setOf("bad"), error.wireIds)
        assertEquals(1, result.forCode(DiagnosticCode.UNCONNECTED_INPUTS).size)
    }

    @Test fun `wire with invalid input or output index is rejected`() {
        val result = report(listOf(c("A", GateType.INPUT), c("Q", GateType.OUTPUT)),
            listOf(w("bad1", "A", "Q", input = -1), w("bad2", "A", "Q", output = 7)))
        assertEquals(setOf("bad1", "bad2"),
            result.forCode(DiagnosticCode.INVALID_PORT).flatMap { it.wireIds }.toSet())
        assertEquals(setOf("Q"), result.forCode(DiagnosticCode.UNCONNECTED_INPUTS).single().componentIds)
    }

    @Test fun `two drivers on one input are an error and include both wires`() {
        val result = report(listOf(c("A", GateType.INPUT), c("B", GateType.INPUT), c("Q", GateType.OUTPUT)),
            listOf(w("a", "A", "Q"), w("b", "B", "Q")))
        val issue = result.forCode(DiagnosticCode.MULTIPLE_CONNECTIONS).single()
        assertEquals(DiagnosticSeverity.ERROR, issue.severity)
        assertEquals(setOf("A", "B", "Q"), issue.componentIds)
        assertEquals(setOf("a", "b"), issue.wireIds)
        assertTrue(issue.detail.contains("разные источники"))
    }

    @Test fun `duplicate connection is identified without calling it different sources`() {
        val result = report(listOf(c("A", GateType.INPUT), c("Q", GateType.OUTPUT)),
            listOf(w("a", "A", "Q"), w("b", "A", "Q")))
        assertTrue(result.forCode(DiagnosticCode.MULTIPLE_CONNECTIONS).single().detail.contains("дублируется"))
    }

    @Test fun `fan out from one output to different inputs is valid`() {
        val result = report(listOf(c("A", GateType.INPUT), c("X", GateType.AND), c("Q", GateType.OUTPUT)),
            listOf(w("1", "A", "X"), w("2", "A", "X", 1), w("3", "X", "Q")))
        assertTrue(result.isEmpty())
    }

    @Test fun `duplicate component and wire ids are errors`() {
        val result = report(listOf(c("A", GateType.INPUT), c("A", GateType.INPUT), c("Q", GateType.OUTPUT)),
            listOf(w("repeat", "A", "Q"), w("repeat", "A", "Q")))
        assertEquals(1, result.forCode(DiagnosticCode.DUPLICATE_COMPONENT_ID).size)
        assertEquals(1, result.forCode(DiagnosticCode.DUPLICATE_WIRE_ID).size)
    }

    @Test fun `invalid built in count is reported without iterating huge port lists`() {
        val result = report(listOf(c("G", GateType.AND).copy(dynamicInputCount = Int.MAX_VALUE)))
        assertEquals(1, result.forCode(DiagnosticCode.INVALID_PORT_COUNT).size)
        assertTrue(result.forCode(DiagnosticCode.UNCONNECTED_INPUTS).isEmpty())
    }

    @Test fun `missing or mismatched custom interface is an error`() {
        val block = c("block", GateType.CUSTOM).copy(
            customGateId = "def", dynamicInputCount = 1, dynamicOutputCount = 1)
        val missing = CircuitDiagnostics.analyze(Circuit(components = listOf(block)))
        assertEquals(1, missing.forCode(DiagnosticCode.INVALID_CUSTOM_BLOCK).size)
        val def = CustomGateDef("def", "Block", listOf("incorrect"), listOf("out"),
            Circuit(components = listOf(c("in", GateType.INPUT), c("out", GateType.OUTPUT))))
        val wrong = CircuitDiagnostics.analyze(Circuit(components = listOf(block), customGates = mapOf("def" to def)))
        assertEquals(1, wrong.forCode(DiagnosticCode.INVALID_CUSTOM_BLOCK).size)
    }

    @Test fun `valid custom interface is accepted`() {
        val block = c("block", GateType.CUSTOM).copy(
            customGateId = "def", dynamicInputCount = 1, dynamicOutputCount = 1)
        val def = CustomGateDef("def", "Block", listOf("in"), listOf("out"),
            Circuit(components = listOf(c("in", GateType.INPUT), c("out", GateType.OUTPUT)),
                wires = listOf(w("inside", "in", "out"))))
        val circuit = Circuit(components = listOf(c("A", GateType.INPUT), block, c("Q", GateType.OUTPUT)),
            wires = listOf(w("1", "A", "block"), w("2", "block", "Q")), customGates = mapOf("def" to def))
        assertTrue(CircuitDiagnostics.analyze(circuit).isEmpty())
    }

    @Test fun `cyclic SCC reports exact members and internal wires not downstream nodes`() {
        val result = report(listOf(c("N1", GateType.NOT), c("N2", GateType.NOT), c("Q", GateType.OUTPUT)),
            listOf(w("12", "N1", "N2"), w("21", "N2", "N1"), w("tail", "N1", "Q")))
        val issue = result.forCode(DiagnosticCode.COMBINATIONAL_FEEDBACK).single()
        assertEquals(DiagnosticSeverity.WARNING, issue.severity)
        assertEquals(setOf("N1", "N2"), issue.componentIds)
        assertEquals(setOf("12", "21"), issue.wireIds)
    }

    @Test fun `self loop and separate cycle are reported independently`() {
        val result = report(listOf(c("S", GateType.NOT), c("A", GateType.NOT), c("B", GateType.NOT)),
            listOf(w("s", "S", "S"), w("a", "A", "B"), w("b", "B", "A")))
        val groups = result.forCode(DiagnosticCode.COMBINATIONAL_FEEDBACK).map { it.componentIds }.toSet()
        assertEquals(setOf(setOf("S"), setOf("A", "B")), groups)
    }

    @Test fun `feedback through explicit memory is not combinational feedback`() {
        val result = report(listOf(c("T", GateType.T_TRIGGER), c("N", GateType.NOT), c("C", GateType.CLOCK)),
            listOf(w("tn", "T", "N"), w("nt", "N", "T"), w("clk", "C", "T", 1)))
        assertTrue(result.forCode(DiagnosticCode.COMBINATIONAL_FEEDBACK).isEmpty())
        assertTrue(result.isEmpty())
    }

    @Test fun `invalid edge cannot create a combinational cycle`() {
        val result = report(listOf(c("A", GateType.NOT), c("B", GateType.NOT)),
            listOf(w("ab", "A", "B"), w("bad", "B", "A", 9)))
        assertEquals(1, result.forCode(DiagnosticCode.INVALID_PORT).size)
        assertTrue(result.forCode(DiagnosticCode.COMBINATIONAL_FEEDBACK).isEmpty())
    }

    @Test fun `deep acyclic circuit can be checked without recursive traversal`() {
        val n = 4000
        val components = listOf(c("in", GateType.INPUT)) +
            (0 until n).map { c("n$it", GateType.NOT) } + c("out", GateType.OUTPUT)
        val wires = listOf(w("first", "in", "n0")) +
            (0 until n - 1).map { w("w$it", "n$it", "n${it + 1}") } +
            w("last", "n${n - 1}", "out")
        assertTrue(report(components, wires).isEmpty())
    }

    @Test fun `diagnostics do not change circuit or depend on input values and positions`() {
        val source = c("A", GateType.INPUT)
        val circuit = Circuit(components = listOf(source, c("G", GateType.NOT)),
            wires = listOf(w("wire", "A", "G")))
        val before = circuit.copy()
        val first = CircuitDiagnostics.analyze(circuit)
        val changed = circuit.copy(components = listOf(source.copy(inputState = true, x = 999f, rotation = 90),
            c("G", GateType.NOT).copy(y = -20f)))
        assertEquals(first, CircuitDiagnostics.analyze(changed))
        assertEquals(before, circuit)
    }
}
