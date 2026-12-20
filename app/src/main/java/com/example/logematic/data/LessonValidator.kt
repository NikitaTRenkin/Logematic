package com.example.logematic.data

import com.example.logematic.core.diagnostics.CircuitDiagnostics
import com.example.logematic.core.diagnostics.DiagnosticSeverity
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.CircuitIndex
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.simulation.SequentialEngine
import com.example.logematic.core.simulation.Simulator
import com.example.logematic.core.simulation.TruthTableGenerator
import com.example.logematic.core.simulation.TruthTableResult
import java.util.Collections
import java.util.IdentityHashMap

/** Расположение, поворот компонентов верхнего уровня и текущие логические уровни не влияют на проверку. */
internal fun Circuit.lessonSnapshot(): Circuit =
    copy(name = "", components = components.map {
        it.copy(x = 0f, y = 0f, rotation = 0, inputState = false)
    })

/** Для упражнений используются отдельные экземпляры симулятора и неизменяемые копии схемы учащегося. */
internal object LessonValidator {
    private val memoryTypes = setOf(
        GateType.D_TRIGGER, GateType.SR_TRIGGER, GateType.JK_TRIGGER, GateType.T_TRIGGER
    )

    fun validateBasics(circuit: Circuit) = checkCombinational(
        circuit, listOf("A"), listOf("Q"), direct = true,
        success = "Вы освоили прямое соединение."
    ) { a -> listOf(a[0]) }

    fun validateAnd(circuit: Circuit) = checkCombinational(
        circuit, listOf("A", "B"), listOf("Q"), requiredType = GateType.AND,
        success = "AND работает правильно."
    ) { a -> listOf(a[0] && a[1]) }

    fun validateNot(circuit: Circuit) = checkCombinational(
        circuit, listOf("A"), listOf("Q"), requiredType = GateType.NOT,
        success = "NOT инвертирует сигнал."
    ) { a -> listOf(!a[0]) }

    fun validateHalfAdder(circuit: Circuit) = checkCombinational(
        circuit, listOf("A", "B"), listOf("Sum", "Carry"), namedOutputs = true,
        success = "Полусумматор работает правильно."
    ) { a -> listOf(a[0] xor a[1], a[0] && a[1]) }

    fun validateMux(circuit: Circuit) = checkCombinational(
        circuit, listOf("A", "B", "Sel"), listOf("Q"), namedInputs = true,
        success = "Мультиплексор правильно выбирает вход."
    ) { a -> listOf(if (a[2]) a[1] else a[0]) }

    fun validateFullAdder(circuit: Circuit) = checkCombinational(
        circuit, listOf("A", "B", "Cin"), listOf("Sum", "Cout"),
        namedInputs = true, namedOutputs = true,
        success = "Полный сумматор работает правильно."
    ) { a ->
        val total = a.count { it }
        listOf(total % 2 == 1, total >= 2)
    }

    fun validateNandXor(circuit: Circuit): LessonCheckResult {
        if (circuit.components.any { it.type !in setOf(GateType.INPUT, GateType.OUTPUT, GateType.NAND) }) {
            return LessonCheckResult.Failure("В этом задании разрешены только Вход, Выход и NAND.")
        }
        return checkCombinational(
            circuit, listOf("A", "B"), listOf("Q"), requiredType = GateType.NAND,
            success = "XOR правильно собран только из NAND."
        ) { a -> listOf(a[0] xor a[1]) }
    }

    private fun checkCombinational(
        circuit: Circuit,
        inputRoles: List<String>,
        outputRoles: List<String>,
        namedInputs: Boolean = false,
        namedOutputs: Boolean = false,
        requiredType: GateType? = null,
        direct: Boolean = false,
        success: String,
        expected: (List<Boolean>) -> List<Boolean>,
    ): LessonCheckResult {
        structuralProblem(circuit)?.let { return LessonCheckResult.Failure(it) }
        val rawInputs = circuit.components.filter { it.type == GateType.INPUT }
        val rawOutputs = circuit.components.filter { it.type == GateType.OUTPUT }
        if (rawInputs.size != inputRoles.size || rawOutputs.size != outputRoles.size) {
            return LessonCheckResult.Failure(
                "Нужно ровно ${inputRoles.size} Вход(а) и ${outputRoles.size} Выход(а). " +
                    "Сейчас: входов ${rawInputs.size}, выходов ${rawOutputs.size}."
            )
        }
        val inputs = named(rawInputs, inputRoles)
            ?: if (namedInputs) return LessonCheckResult.Failure(
                "Переименуйте входы: ${inputRoles.joinToString()}. Имена должны быть уникальными."
            ) else rawInputs
        val outputs = named(rawOutputs, outputRoles)
            ?: if (namedOutputs) return LessonCheckResult.Failure(
                "Переименуйте выходы: ${outputRoles.joinToString()}. Имена должны быть уникальными."
            ) else rawOutputs
        if (requiredType != null && circuit.components.none { it.type == requiredType }) {
            return LessonCheckResult.Failure("Добавьте компонент ${requiredType.label}.")
        }
        if (direct && !isDirect(circuit, inputs.single(), outputs.single(), 0)) {
            return LessonCheckResult.Failure("Соедините Вход напрямую с Выходом.")
        }

        // Используется общий генератор таблиц истинности, который отклоняет схемы с памятью
        // и нестабильные комбинации входов, в том числе при наличии вложенных блоков памяти.
        val evaluation = TruthTableGenerator.analyze(circuit, Simulator())
        if (evaluation is TruthTableResult.Failure) return LessonCheckResult.Failure(evaluation.message)
        val rows = (evaluation as TruthTableResult.Success).rows.sortedBy { row ->
            inputs.fold(0) { number, input ->
                number * 2 + (if (row.inputs[input.id] == true) 1 else 0)
            }
        }
        val cases = rows.map { row ->
            val values = inputs.map { row.inputs.getValue(it.id) }
            val wanted = expected(values)
            val actual = outputs.map { row.outputs[it.id] }
            val scenario = inputRoles.zip(values).joinToString(", ") { (role, level) ->
                "$role=${bit(level)}"
            }
            LessonCase(
                scenario = scenario,
                expected = outputRoles.zip(wanted).joinToString(", ") { (role, level) -> "$role=${bit(level)}" },
                actual = outputRoles.zip(actual).joinToString(", ") { (role, level) -> "$role=${level?.let(::bit) ?: "?"}" },
                passed = actual == wanted,
            )
        }
        return report(cases, success)
    }

    // Проверяются только используемые блоки. Неиспользуемое определение не должно
    // мешать проверке корректно собранного упражнения.
    private fun structuralProblem(circuit: Circuit): String? {
        val seen = Collections.newSetFromMap(IdentityHashMap<Circuit, Boolean>())
        fun inspect(current: Circuit, depth: Int): String? {
            if (depth >= 32) return "Превышена глубина вложенных блоков."
            if (!seen.add(current)) return null
            val error = CircuitDiagnostics.analyze(current).firstOrNull {
                it.severity == DiagnosticSeverity.ERROR
            }
            if (error != null) return "${error.title}. ${error.detail} Откройте диагностику схемы."
            for (component in current.components) {
                if (component.type != GateType.CUSTOM) continue
                val inner = component.customGateId?.let { current.customGates[it] }?.internalCircuit
                    ?: return "Не найдено определение блока."
                val problem = inspect(inner, depth + 1)
                if (problem != null) return "Блок ${component.label.ifBlank { component.type.label }}: $problem"
            }
            return null
        }
        return inspect(circuit, 0)
    }

    private fun named(components: List<Component>, roles: List<String>): List<Component>? {
        val ordered = roles.map { role ->
            components.singleOrNull { it.label.trim().equals(role, ignoreCase = true) } ?: return null
        }
        return ordered
    }

    private fun isDirect(circuit: Circuit, source: Component, target: Component, input: Int): Boolean {
        val wire = CircuitIndex(circuit).incomingWire(target.id, input) ?: return false
        return wire.fromComponentId == source.id && wire.fromOutputIndex == 0
    }

    private data class Vector(val data: List<Boolean>, val clock: Boolean, val q: Boolean)
    private fun v(data: Int, clock: Int, q: Int) = Vector(listOf(data == 1), clock == 1, q == 1)
    private fun jk(j: Int, k: Int, clock: Int, q: Int) =
        Vector(listOf(j == 1, k == 1), clock == 1, q == 1)

    fun validateDLatch(circuit: Circuit) = checkSequence(
        circuit, GateType.D_TRIGGER, listOf("D"), listOf(
            v(0, 0, 0), v(1, 0, 0), v(1, 1, 1),
            v(0, 1, 0), v(1, 1, 1), v(1, 0, 1),
            v(0, 0, 1), v(0, 1, 0),
        ), "D-защёлка корректно следует за D и хранит состояние."
    )

    fun validateTCounter(circuit: Circuit) = checkSequence(
        circuit, GateType.T_TRIGGER, listOf("T"), listOf(
            v(0, 0, 0), v(1, 0, 0), v(1, 1, 1),
            v(1, 0, 1), v(1, 1, 0), v(1, 0, 0), v(1, 1, 1),
            v(0, 1, 1), v(0, 0, 1), v(0, 1, 1),
            v(1, 1, 1),
        ), "T-триггер переключается только на передних фронтах при T=1."
    )

    fun validateJk(circuit: Circuit) = checkSequence(
        circuit, GateType.JK_TRIGGER, listOf("J", "K"), listOf(
            jk(0, 0, 0, 0), jk(0, 0, 1, 0), jk(0, 0, 0, 0),
            jk(1, 0, 0, 0), jk(1, 0, 1, 1), jk(1, 0, 0, 1),
            jk(0, 0, 0, 1), jk(0, 0, 1, 1), jk(0, 0, 0, 1),
            jk(0, 1, 0, 1), jk(0, 1, 1, 0), jk(0, 1, 0, 0),
            jk(1, 1, 0, 0), jk(1, 1, 1, 1), jk(1, 1, 0, 1),
            jk(1, 1, 1, 0), jk(1, 0, 1, 0),
        ), "JK-триггер корректно хранит, устанавливает, сбрасывает и переключает Q."
    )

    private fun checkSequence(
        circuit: Circuit,
        memoryType: GateType,
        roles: List<String>,
        vectors: List<Vector>,
        success: String,
    ): LessonCheckResult {
        structuralProblem(circuit)?.let { return LessonCheckResult.Failure(it) }
        val inputs = circuit.components.filter { it.type == GateType.INPUT }
        val clocks = circuit.components.filter { it.type == GateType.CLOCK }
        val outputs = circuit.components.filter { it.type == GateType.OUTPUT }
        val memory = circuit.components.filter { it.type in memoryTypes }
        if (inputs.size != roles.size || clocks.size != 1 || outputs.size != 1 ||
            memory.size != 1 || memory.single().type != memoryType
        ) {
            return LessonCheckResult.Failure(
                "Нужно: ${roles.size} Вход(а) (${roles.joinToString()}), один Такт, " +
                    "один ${memoryType.label} и один Выход Q."
            )
        }
        if (circuit.components.any { it.type == GateType.CUSTOM }) {
            return LessonCheckResult.Failure("Для этого урока используйте явный триггер без пользовательских блоков.")
        }
        val data = named(inputs, roles)
            ?: if (roles.size > 1) return LessonCheckResult.Failure("Назовите входы ${roles.joinToString()}.") else inputs
        val trigger = memory.single()
        val clock = clocks.single()
        val output = outputs.single()
        for (i in data.indices) {
            if (!isDirect(circuit, data[i], trigger, i)) {
                return LessonCheckResult.Failure("Соедините ${roles[i]} непосредственно с портом ${roles[i]} триггера.")
            }
        }
        if (!isDirect(circuit, clock, trigger, roles.size)) {
            return LessonCheckResult.Failure("Соедините Такт непосредственно с портом C триггера.")
        }
        if (!isDirect(circuit, trigger, output, 0)) {
            return LessonCheckResult.Failure("Соедините выход триггера с Выходом Q.")
        }

        // Проверка начинается с известного нулевого состояния на отдельной копии схемы.
        // Состояние выходов триггеров и тактовых сигналов в редакторе не меняется.
        val engine = SequentialEngine()
        var step = engine.evaluate(circuit.lessonSnapshot())
        val cases = mutableListOf<LessonCase>()
        var previousClock = false
        var unstable = false
        for ((index, vector) in vectors.withIndex()) {
            if (index > 0 && !unstable && step.result.converged) {
                val levels = data.mapIndexed { i, component -> component.id to vector.data[i] }.toMap() +
                    (clock.id to vector.clock)
                val driven = step.circuit.copy(components = step.circuit.components.map {
                    if (it.id in levels) it.copy(inputState = levels.getValue(it.id)) else it
                })
                step = engine.transition(step.circuit, driven)
            }
            val edge = when {
                vector.clock && !previousClock -> " ↑"
                !vector.clock && previousClock -> " ↓"
                else -> ""
            }
            val scenario = "Шаг $index: " + roles.zip(vector.data).joinToString(", ") { (role, value) ->
                "$role=${bit(value)}"
            } + ", C=${bit(vector.clock)}$edge"
            val actual = if (!unstable && step.result.converged) step.result.valueOf(output.id) else null
            val resultText = when {
                unstable -> "Не проверено"
                !step.result.converged -> "Нет устойчивого результата"
                actual == null -> "Нет значения Q"
                else -> "Q=${bit(actual)}"
            }
            cases += LessonCase(scenario, "Q=${bit(vector.q)}", resultText, actual == vector.q)
            if (!step.result.converged) unstable = true
            previousClock = vector.clock
        }
        return report(cases, success)
    }

    private fun bit(value: Boolean): Int = if (value) 1 else 0

    private fun report(cases: List<LessonCase>, success: String): LessonCheckResult {
        require(cases.isNotEmpty())
        val firstFailure = cases.firstOrNull { !it.passed }
        return if (firstFailure == null) {
            LessonCheckResult.Success("$success Пройдено ${cases.size}/${cases.size}.", cases)
        } else {
            LessonCheckResult.Failure(
                "Пройдено ${cases.count { it.passed }}/${cases.size}. " +
                    "${firstFailure.scenario}: ожидалось ${firstFailure.expected}, получено ${firstFailure.actual}.",
                cases
            )
        }
    }
}
