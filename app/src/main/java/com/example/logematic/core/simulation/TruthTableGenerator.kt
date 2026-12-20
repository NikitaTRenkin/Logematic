package com.example.logematic.core.simulation

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.GateType

data class TruthTableRow(
    val inputs: Map<String, Boolean>,
    val outputs: Map<String, Boolean>
)

sealed interface TruthTableResult {
    data class Success(val rows: List<TruthTableRow>) : TruthTableResult
    data class Failure(val message: String) : TruthTableResult
}

object TruthTableGenerator {
    private val statefulTypes = setOf(
        GateType.CLOCK, GateType.D_TRIGGER, GateType.SR_TRIGGER,
        GateType.JK_TRIGGER, GateType.T_TRIGGER
    )

    private fun isCombinational(circuit: Circuit, depth: Int = 0): Boolean {
        if (depth >= 32) return false
        return circuit.components.all { c ->
            when {
                c.type in statefulTypes -> false
                c.type == GateType.CUSTOM -> {
                    val inner = c.customGateId?.let { circuit.customGates[it] }?.internalCircuit
                    inner != null && isCombinational(inner, depth + 1)
                }
                else -> true
            }
        }
    }

    // Метод, возвращающий список строк, сохраняется для вызовов без диагностики.
    fun generate(circuit: Circuit, simulator: Simulator): List<TruthTableRow> =
        (analyze(circuit, simulator) as? TruthTableResult.Success)?.rows.orEmpty()

    fun analyze(circuit: Circuit, simulator: Simulator): TruthTableResult {
        val inputComponents = circuit.components.filter { it.type == GateType.INPUT }
        val outputComponents = circuit.components.filter { it.type == GateType.OUTPUT }

        if (inputComponents.size !in 1..6 || outputComponents.isEmpty()) {
            return TruthTableResult.Failure("Нужно от 1 до 6 входов и хотя бы один выход.")
        }
        if (!isCombinational(circuit)) {
            return TruthTableResult.Failure("Таблица истинности предназначена для комбинационных схем. Для схем с памятью используйте временную диаграмму.")
        }

        val result = mutableListOf<TruthTableRow>()
        val n = inputComponents.size
        val totalCombinations = 1 shl n

        for (i in 0 until totalCombinations) {
            var tempCircuit = circuit
            val inputStates = mutableMapOf<String, Boolean>()

            for (j in 0 until n) {
                val isHigh = (i and (1 shl j)) != 0
                tempCircuit = tempCircuit.updateComponent(inputComponents[j].id) {
                    it.copy(inputState = isHigh)
                }
                inputStates[inputComponents[j].id] = isHigh
            }

            val simResult = simulator.evaluate(tempCircuit)
            if (!simResult.converged) {
                return TruthTableResult.Failure("Схема не стабилизируется для комбинации №${i + 1}. Проверьте соединения.")
            }
            val outputStates = outputComponents.associate { comp ->
                comp.id to (simResult.valueOf(comp.id) ?: false)
            }
            result.add(TruthTableRow(inputStates, outputStates))
        }
        return TruthTableResult.Success(result)
    }
}