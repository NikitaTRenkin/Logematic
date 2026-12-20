package com.example.logematic.core.benchmark

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire

internal enum class BenchmarkOperation(val label: String) {
    EVALUATE("Стабилизация"), CLOCK_STEP("Шаг такта")
}

internal data class BenchmarkScenario(
    val id: String,
    val name: String,
    val operation: BenchmarkOperation,
    val circuit: Circuit,
    val expectedOutputs: Map<String, Boolean>,
)

/** Воспроизводимые независимые тестовые схемы не сохраняются в библиотеке пользователя. */
internal object BenchmarkScenarios {
    fun standard(): List<BenchmarkScenario> = listOf(
        inverterLanes(5, 8),
        inverterLanes(20, 8),
        inverterLanes(50, 8),
        inverterLanes(1, 100),
        tCounters(20),
    )

    fun inverterLanes(lanes: Int, gates: Int): BenchmarkScenario {
        require(lanes in 1..100 && gates in 1..250)
        val components = mutableListOf<Component>()
        val wires = mutableListOf<Wire>()
        val expected = linkedMapOf<String, Boolean>()
        for (lane in 0 until lanes) {
            val input = "i_$lane"
            val high = lane % 2 == 0
            components += Component(input, GateType.INPUT, inputState = high)
            var previous = input
            for (g in 0 until gates) {
                val id = "n_${lane}_$g"
                components += Component(id, GateType.NOT)
                wires += Wire("w_${lane}_$g", previous, 0, id, 0)
                previous = id
            }
            val output = "q_$lane"
            components += Component(output, GateType.OUTPUT)
            wires += Wire("w_${lane}_out", previous, 0, output, 0)
            expected[output] = if (gates % 2 == 0) high else !high
        }
        val id = "not_${lanes}x$gates"
        return BenchmarkScenario(id, "$lanes × $gates NOT", BenchmarkOperation.EVALUATE,
            Circuit(id = id, name = id, components = components, wires = wires), expected)
    }

    fun tCounters(count: Int): BenchmarkScenario {
        require(count in 1..100)
        val components = mutableListOf<Component>()
        val wires = mutableListOf<Wire>()
        val expected = linkedMapOf<String, Boolean>()
        repeat(count) { i ->
            val t = "t_$i"
            val c = "c_$i"
            val ff = "ff_$i"
            val q = "q_$i"
            // Изначально вход переключения равен единице, такт и выход равны нулю. После шага такт и выход должны стать единицами.
            components += Component(t, GateType.INPUT, inputState = true)
            components += Component(c, GateType.CLOCK, inputState = false)
            components += Component(ff, GateType.T_TRIGGER, inputState = false)
            components += Component(q, GateType.OUTPUT)
            wires += Wire("w_${i}_t", t, 0, ff, 0)
            wires += Wire("w_${i}_c", c, 0, ff, 1)
            wires += Wire("w_${i}_q", ff, 0, q, 0)
            expected[q] = true
        }
        val id = "t_step_$count"
        return BenchmarkScenario(id, "$count T-триггеров", BenchmarkOperation.CLOCK_STEP,
            Circuit(id = id, name = id, components = components, wires = wires), expected)
    }
}
