package com.example.logematic.core.benchmark

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.simulation.SequentialEngine
import com.example.logematic.core.simulation.SimulationResult
import com.example.logematic.core.simulation.Simulator
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.ceil

internal data class BenchmarkConfig(val warmupPairs: Int = 5, val measuredPairs: Int = 20) {
    init {
        require(warmupPairs in 0..100 && measuredPairs in 1..100)
    }
}

internal data class BenchmarkSample(
    val indexedNanos: Long,
    val linearNanos: Long,
    val indexedFirst: Boolean,
)

internal data class BenchmarkStats(
    val medianNanos: Double,
    val p95Nanos: Long,
    val minNanos: Long,
    val maxNanos: Long,
) {
    companion object {
        fun from(values: List<Long>): BenchmarkStats {
            require(values.isNotEmpty() && values.all { it >= 0 })
            val sorted = values.sorted()
            val n = sorted.size
            val median = if (n % 2 == 0)
                sorted[n / 2 - 1] / 2.0 + sorted[n / 2] / 2.0
            else sorted[n / 2].toDouble()
            val p95 = sorted[ceil(n * 0.95).toInt() - 1]
            return BenchmarkStats(median, p95, sorted.first(), sorted.last())
        }
    }
}

internal data class BenchmarkRow(
    val scenarioId: String,
    val name: String,
    val operation: BenchmarkOperation,
    val components: Int,
    val wires: Int,
    val samples: List<BenchmarkSample>,
) {
    val indexed = BenchmarkStats.from(samples.map { it.indexedNanos })
    val linear = BenchmarkStats.from(samples.map { it.linearNanos })
    val medianSpeedup: Double?
        get() = if (indexed.medianNanos > 0) linear.medianNanos / indexed.medianNanos else null
}

internal data class BenchmarkReport(
    val config: BenchmarkConfig,
    val rows: List<BenchmarkRow>,
)

internal data class BenchmarkProgress(
    val completedPairs: Int, val totalPairs: Int, val scenario: String, val warmup: Boolean
)

internal data class BenchmarkDevice(
    val timestamp: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val buildType: String,
    val appVersion: String,
)

/**
 * Оба варианта используют один алгоритм моделирования. Отличается только способ поиска входящих соединений.
 * Каждый расчет начинается с одного и того же неизменяемого состояния схемы.
 * Корректность и совпадение результатов проверяются после завершения замера.
 */
internal class BenchmarkRunner(
    private val simulator: Simulator = Simulator(),
    private val nowNanos: () -> Long = System::nanoTime,
) {
    private val engine = SequentialEngine(simulator)
    private data class Outcome(val circuit: Circuit, val result: SimulationResult)
    private data class Timed(val outcome: Outcome, val nanos: Long)

    private fun execute(scenario: BenchmarkScenario, indexed: Boolean): Outcome {
        val evaluate: (Circuit) -> SimulationResult =
            if (indexed) simulator::evaluate else simulator::evaluateLinearReference
        return when (scenario.operation) {
            BenchmarkOperation.EVALUATE -> Outcome(scenario.circuit, evaluate(scenario.circuit))
            BenchmarkOperation.CLOCK_STEP -> {
                val step = engine.step(scenario.circuit, evaluate)
                Outcome(step.circuit, step.result)
            }
        }
    }

    private fun measure(scenario: BenchmarkScenario, indexed: Boolean): Timed {
        val start = nowNanos()
        val outcome = execute(scenario, indexed)
        val elapsed = (nowNanos() - start).coerceAtLeast(0L)
        return Timed(outcome, elapsed)
    }

    private fun pair(scenario: BenchmarkScenario, indexedFirst: Boolean): BenchmarkSample {
        val indexed: Timed
        val linear: Timed
        if (indexedFirst) {
            indexed = measure(scenario, true)
            linear = measure(scenario, false)
        } else {
            linear = measure(scenario, false)
            indexed = measure(scenario, true)
        }
        check(indexed.outcome.result.converged && linear.outcome.result.converged) {
            "${scenario.name}: один из расчётов не стабилизировался."
        }
        check(indexed.outcome == linear.outcome) {
            "${scenario.name}: варианты расчёта дали разные состояния."
        }
        check(scenario.expectedOutputs.all { (id, value) ->
            indexed.outcome.result.valueOf(id) == value
        }) { "${scenario.name}: результат не совпал с эталонной функцией." }
        return BenchmarkSample(indexed.nanos, linear.nanos, indexedFirst)
    }

    suspend fun run(
        scenarios: List<BenchmarkScenario> = BenchmarkScenarios.standard(),
        config: BenchmarkConfig = BenchmarkConfig(),
        onProgress: suspend (BenchmarkProgress) -> Unit = {},
    ): BenchmarkReport {
        require(scenarios.isNotEmpty())
        val pairs = config.warmupPairs + config.measuredPairs
        var completed = 0
        val total = scenarios.size * pairs
        val rows = mutableListOf<BenchmarkRow>()
        scenarios.forEach { scenario ->
            val timings = mutableListOf<BenchmarkSample>()
            for (i in 0 until pairs) {
                currentCoroutineContext().ensureActive()
                val isWarmup = i < config.warmupPairs
                onProgress(BenchmarkProgress(completed, total, scenario.name, isWarmup))
                // Порядок выполнения вариантов чередуется при прогреве и измерениях.
                val sample = pair(scenario, indexedFirst = i % 2 == 0)
                if (!isWarmup) timings += sample
                completed++
            }
            rows += BenchmarkRow(scenario.id, scenario.name, scenario.operation,
                scenario.circuit.components.size, scenario.circuit.wires.size, timings.toList())
        }
        currentCoroutineContext().ensureActive()
        onProgress(BenchmarkProgress(total, total, "", false))
        return BenchmarkReport(config, rows.toList())
    }
}

/** Исходные парные замеры без подстановки значений и зависимости от региональных настроек. */
internal fun BenchmarkReport.toCsv(device: BenchmarkDevice): String = buildString {
    fun field(value: Any?): String = "\"" + value.toString().replace("\"", "\"\"") + "\""
    fun row(values: List<Any?>) {
        append(values.joinToString(",") { field(it) }).append('\n')
    }
    row(listOf("schema", "timestamp", "manufacturer", "model", "android_version", "api_level",
        "build_type", "app_version", "scenario", "operation", "components", "wires",
        "warmup_pairs", "measured_pairs", "sample", "first", "indexed_ns", "linear_ns", "validated"))
    rows.forEach { result ->
        result.samples.forEachIndexed { index, sample ->
            row(listOf(1, device.timestamp, device.manufacturer, device.model, device.androidVersion,
                device.apiLevel, device.buildType, device.appVersion, result.scenarioId,
                result.operation.name, result.components, result.wires, config.warmupPairs,
                config.measuredPairs, index + 1, if (sample.indexedFirst) "indexed" else "linear",
                sample.indexedNanos, sample.linearNanos, true))
        }
    }
}
