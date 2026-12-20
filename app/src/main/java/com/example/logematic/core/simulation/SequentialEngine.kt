package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.GateType

data class SimulationStep(val circuit: Circuit, val result: SimulationResult)

/**
 * Дискретное моделирование элементов памяти верхнего уровня.
 * Источники тактового сигнала переключаются одновременно. Триггеры считывают входы по положительному фронту.
 * Защелки стабилизируются при полученных уровнях сигналов. Производные тактовые сигналы
 * от выходов триггеров не вызывают повторное тактирование в пределах одного шага.
 */
class SequentialEngine(private val simulator: Simulator = Simulator()) {
    fun evaluate(circuit: Circuit, evaluate: (Circuit) -> SimulationResult = simulator::evaluate): SimulationStep =
        settleLatches(circuit, evaluate(circuit), evaluate)

    fun step(circuit: Circuit, evaluate: (Circuit) -> SimulationResult = simulator::evaluate): SimulationStep {
        val components = circuit.components.map {
            if (it.type == GateType.CLOCK) it.copy(inputState = !it.inputState) else it
        }
        val driven = if (components == circuit.components) circuit else circuit.copy(components = components)
        return transition(circuit, driven, evaluate)
    }

    /** Применение изменения входа или тактового сигнала во время симуляции. */
    fun transition(
        before: Circuit,
        driven: Circuit,
        evaluate: (Circuit) -> SimulationResult = simulator::evaluate
    ): SimulationStep {
        val hasEdgeTriggered = driven.components.any {
            it.type == GateType.JK_TRIGGER || it.type == GateType.T_TRIGGER
        }
        val beforeSignals = if (hasEdgeTriggered) evaluate(before) else null
        val afterSignals = evaluate(driven)
        if (!afterSignals.converged) return SimulationStep(driven, afterSignals)
        val updated = driven.components.map { c ->
            val old = beforeSignals?.stateOf(c.id)?.inputValues
            val new = afterSignals.stateOf(c.id)?.inputValues
            fun rising(index: Int): Boolean =
                beforeSignals?.converged == true &&
                    old?.getOrNull(index) == false && new?.getOrNull(index) == true

            val q = when (c.type) {
                GateType.JK_TRIGGER -> if (rising(2)) {
                    val j = old?.getOrNull(0) == true
                    val k = old?.getOrNull(1) == true
                    when {
                        j && k -> !c.inputState
                        j -> true
                        k -> false
                        else -> c.inputState
                    }
                } else c.inputState
                GateType.T_TRIGGER -> if (rising(1) && old?.getOrNull(0) == true)
                    !c.inputState else c.inputState
                else -> c.inputState
            }
            if (q == c.inputState) c else c.copy(inputState = q)
        }
        val clocked = if (updated == driven.components) driven else driven.copy(components = updated)
        val result = if (clocked === driven) afterSignals else evaluate(clocked)
        return settleLatches(clocked, result, evaluate)
    }

    private fun settleLatches(
        initial: Circuit,
        initialResult: SimulationResult,
        evaluate: (Circuit) -> SimulationResult
    ): SimulationStep {
        if (initial.components.none { it.type == GateType.D_TRIGGER || it.type == GateType.SR_TRIGGER }) {
            return SimulationStep(initial, initialResult)
        }
        var current = initial
        var result = initialResult
        val limit = minOf(1000, initial.components.size * 2 + 10)
        var previous: List<Boolean>? = null
        for (iteration in 0 until limit) {
            if (!result.converged) {
                // При нестабильном переходе сохраняется прежнее состояние памяти.
                return SimulationStep(initial, initialResult.copy(converged = false, issue = result.issue))
            }
            var srConflict = false
            val updated = current.components.map { c ->
                val inputs = result.stateOf(c.id)?.inputValues.orEmpty()
                fun high(index: Int) = inputs.getOrNull(index) == true
                val q = when (c.type) {
                    GateType.D_TRIGGER -> if (high(1)) high(0) else c.inputState
                    GateType.SR_TRIGGER -> when {
                        high(0) && high(1) -> { srConflict = true; c.inputState }
                        high(0) -> true
                        high(1) -> false
                        else -> c.inputState
                    }
                    else -> c.inputState
                }
                if (q == c.inputState) c else c.copy(inputState = q)
            }
            if (updated == current.components) {
                val finalResult = if (srConflict) result.copy(
                    converged = false, issue = SimulationIssue.SR_CONFLICT
                ) else result
                return SimulationStep(current, finalResult)
            }
            val states = updated.map { it.inputState }
            if (states == previous) break
            previous = current.components.map { it.inputState }
            current = current.copy(components = updated)
            result = evaluate(current)
        }
        return SimulationStep(initial, initialResult.copy(
            converged = false, issue = SimulationIssue.LATCH_UNSTABLE
        ))
    }
}
