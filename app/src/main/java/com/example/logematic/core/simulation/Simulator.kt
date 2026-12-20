package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.CircuitIndex
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire

data class ComponentState(
    val inputValues: List<Boolean>,
    val outputValues: List<Boolean>,
) {
    val value: Boolean
        get() = outputValues.firstOrNull() ?: inputValues.firstOrNull() ?: false
}

enum class SimulationIssue {
    OSCILLATION, ITERATION_LIMIT, INVALID_CUSTOM_BLOCK, NESTING_LIMIT,
    SR_CONFLICT, LATCH_UNSTABLE
}

data class SimulationResult(
    val states: Map<String, ComponentState>,
    val converged: Boolean,
    val iterations: Int,
    val issue: SimulationIssue? = null,
) {
    fun stateOf(componentId: String): ComponentState? = states[componentId]
    fun valueOf(componentId: String): Boolean? = states[componentId]?.value
    fun outputValueOf(componentId: String, index: Int): Boolean? =
        states[componentId]?.outputValues?.getOrNull(index)
}

fun SimulationResult.wireValue(circuit: Circuit, wireId: String): Boolean {
    val wire = circuit.wires.firstOrNull { it.id == wireId } ?: return false
    return states[wire.fromComponentId]?.outputValues?.getOrNull(wire.fromOutputIndex) ?: false
}

class Simulator(
    private val hardMaxIterations: Int = 1000,
) {
    fun evaluate(circuit: Circuit): SimulationResult = evaluate(circuit, depth = 0, indexed = true)

    /** Эталонный вариант для сравнения производительности использует тот же алгоритм, но ищет провод перебором.
     * Он не воспроизводит целиком прежнюю версию приложения и не является отдельным алгоритмом моделирования.
     */
    internal fun evaluateLinearReference(circuit: Circuit): SimulationResult =
        evaluate(circuit, depth = 0, indexed = false)

    private class InputLookup(private val circuit: Circuit, indexed: Boolean) {
        private val index = if (indexed) CircuitIndex(circuit) else null

        fun incomingWire(componentId: String, inputIndex: Int): Wire? {
            val current = index
            return if (current != null) current.incomingWire(componentId, inputIndex)
            else circuit.wires.firstOrNull {
                it.toComponentId == componentId && it.toInputIndex == inputIndex
            }
        }
    }

    private fun evaluate(circuit: Circuit, depth: Int, indexed: Boolean): SimulationResult {
        val index = InputLookup(circuit, indexed)
        val limit = minOf(hardMaxIterations, circuit.components.size * 2 + 10)

        var outputs: Map<String, List<Boolean>> = circuit.components
            .filter { it.outputPortCount > 0 }
            .associate { it.id to List(it.outputPortCount) { false } }

        if (depth >= 32) {
            return buildResult(circuit, index, outputs, false, 0, SimulationIssue.NESTING_LIMIT)
        }

        // Два предыдущих состояния позволяют обнаружить колебания с периодом два.
        var previous: Map<String, List<Boolean>>? = null
        for (iter in 1..limit) {
            var issue: SimulationIssue? = null
            val next = mutableMapOf<String, List<Boolean>>()
            for (comp in circuit.components) {
                if (comp.outputPortCount == 0) continue
                val inputs = readInputs(index, comp, outputs)
                val out = evaluateGate(circuit, comp, inputs, depth, indexed) { problem ->
                    if (issue == null) issue = problem
                } ?: continue
                next[comp.id] = out
            }
            if (next == outputs) {
                return buildResult(circuit, index, next, converged = issue == null, iterations = iter, issue = issue)
            }
            if (next == previous) {
                return buildResult(circuit, index, next, false, iter, issue ?: SimulationIssue.OSCILLATION)
            }
            previous = outputs
            outputs = next
        }
        return buildResult(circuit, index, outputs, false, limit, SimulationIssue.ITERATION_LIMIT)
    }

    private fun readInputs(
        index: InputLookup,
        component: Component,
        outputs: Map<String, List<Boolean>>,
    ): List<Boolean> = (0 until component.inputPortCount).map { idx ->
        val wire = index.incomingWire(component.id, idx)
        if (wire == null) false
        else outputs[wire.fromComponentId]?.getOrNull(wire.fromOutputIndex) ?: false
    }

    private fun evaluateGate(
        circuit: Circuit,
        component: Component,
        inputs: List<Boolean>,
        depth: Int,
        indexed: Boolean,
        reportIssue: (SimulationIssue) -> Unit
    ): List<Boolean>? {
        fun i(k: Int) = inputs.getOrElse(k) { false }
        return when (component.type) {
            GateType.INPUT, GateType.CLOCK,
            GateType.D_TRIGGER, GateType.SR_TRIGGER,
            GateType.JK_TRIGGER, GateType.T_TRIGGER -> listOf(component.inputState)

            GateType.OUTPUT,
            GateType.SEVEN_SEGMENT,
            GateType.BUZZER -> null

            GateType.AND    -> listOf(i(0) && i(1))
            GateType.OR     -> listOf(i(0) || i(1))
            GateType.NOT    -> listOf(!i(0))
            GateType.NAND   -> listOf(!(i(0) && i(1)))
            GateType.NOR    -> listOf(!(i(0) || i(1)))
            GateType.XOR    -> listOf(i(0) != i(1))
            GateType.XNOR   -> listOf(i(0) == i(1))

            GateType.MUX -> listOf(if (i(2)) i(1) else i(0))

            GateType.HALF_ADDER -> {
                val sum = i(0) != i(1)
                val carry = i(0) && i(1)
                listOf(sum, carry)
            }

            GateType.FULL_ADDER -> {
                val a = i(0)
                val b = i(1)
                val cin = i(2)
                val sum = a != b != cin
                val cout = (a && b) || (cin && (a != b))
                listOf(sum, cout)
            }

            GateType.CUSTOM -> {
                val customDef = component.customGateId?.let { circuit.customGates[it] }
                if (customDef == null ||
                    customDef.inputIds.size != component.inputPortCount ||
                    customDef.outputIds.size != component.outputPortCount
                ) {
                    reportIssue(SimulationIssue.INVALID_CUSTOM_BLOCK)
                    return List(component.outputPortCount) { false }
                }

                val innerIndex = CircuitIndex(customDef.internalCircuit)
                if (customDef.inputIds.any { innerIndex.component(it)?.type != GateType.INPUT } ||
                    customDef.outputIds.any { innerIndex.component(it)?.type != GateType.OUTPUT }
                ) {
                    reportIssue(SimulationIssue.INVALID_CUSTOM_BLOCK)
                    return List(component.outputPortCount) { false }
                }
                val inputStates = customDef.inputIds.mapIndexed { i, id ->
                    id to inputs.getOrElse(i) { false }
                }.toMap()
                val innerCircuit = customDef.internalCircuit.copy(
                    components = customDef.internalCircuit.components.map { c ->
                        inputStates[c.id]?.let { c.copy(inputState = it) } ?: c
                    }
                )
                val innerSim = evaluate(innerCircuit, depth + 1, indexed)
                if (!innerSim.converged) {
                    reportIssue(innerSim.issue ?: SimulationIssue.ITERATION_LIMIT)
                }
                customDef.outputIds.map { outId -> innerSim.valueOf(outId) ?: false }
            }
        }
    }

    private fun buildResult(
        circuit: Circuit,
        index: InputLookup,
        outputs: Map<String, List<Boolean>>,
        converged: Boolean,
        iterations: Int,
        issue: SimulationIssue? = null,
    ): SimulationResult {
        val states = circuit.components.associate { comp ->
            comp.id to ComponentState(
                inputValues = readInputs(index, comp, outputs),
                outputValues = if (comp.outputPortCount > 0)
                    outputs[comp.id] ?: List(comp.outputPortCount) { false }
                else emptyList(),
            )
        }
        return SimulationResult(states, converged, iterations, issue)
    }
}