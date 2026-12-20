package com.example.logematic.core.diagnostics

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.CircuitIndex
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire

internal enum class DiagnosticSeverity { ERROR, WARNING }

internal enum class DiagnosticCode {
    EMPTY_CIRCUIT, DUPLICATE_COMPONENT_ID, DUPLICATE_WIRE_ID,
    INVALID_PORT_COUNT, INVALID_CUSTOM_BLOCK, MISSING_ENDPOINT,
    INVALID_PORT, MULTIPLE_CONNECTIONS, UNCONNECTED_INPUTS,
    ISOLATED_COMPONENT, UNUSED_OUTPUTS, COMBINATIONAL_FEEDBACK
}

internal data class CircuitDiagnostic(
    val code: DiagnosticCode,
    val severity: DiagnosticSeverity,
    val title: String,
    val detail: String,
    val componentIds: Set<String> = emptySet(),
    val wireIds: Set<String> = emptySet(),
)

/**
 * Проверка структуры выполняется без симуляции, изменения логических сигналов и истории.
 * Учитываются только соединения между существующими компонентами с допустимыми индексами портов.
 */
internal object CircuitDiagnostics {
    fun analyze(circuit: Circuit): List<CircuitDiagnostic> {
        val issues = mutableListOf<CircuitDiagnostic>()
        fun error(code: DiagnosticCode, title: String, detail: String,
                  components: Set<String> = emptySet(), wires: Set<String> = emptySet()) {
            issues += CircuitDiagnostic(code, DiagnosticSeverity.ERROR, title, detail, components, wires)
        }
        fun warning(code: DiagnosticCode, title: String, detail: String,
                    components: Set<String> = emptySet(), wires: Set<String> = emptySet()) {
            issues += CircuitDiagnostic(code, DiagnosticSeverity.WARNING, title, detail, components, wires)
        }
        if (circuit.components.isEmpty()) {
            warning(DiagnosticCode.EMPTY_CIRCUIT, "Пустая схема", "Добавьте компоненты и соединения, чтобы проверить схему.")
        }

        // При повторении идентификатора используется первый компонент, как в индексе схемы. Повтор отмечается как ошибка.
        val components = linkedMapOf<String, Component>()
        circuit.components.forEach { component ->
            if (components.putIfAbsent(component.id, component) != null) {
                error(DiagnosticCode.DUPLICATE_COMPONENT_ID, "Повторяется идентификатор компонента",
                    "Несколько компонентов имеют ID «${component.id}». Связи неоднозначны.",
                    setOf(component.id))
            }
        }
        val invalidCounts = mutableSetOf<String>()
        val invalidCustom = mutableSetOf<String>()
        val checkedInterfaces = mutableMapOf<String, Boolean>()
        components.values.forEach { component ->
            // Число портов встроенных компонентов не может изменяться.
            if (component.inputPortCount < 0 || component.outputPortCount < 0 ||
                (component.type != GateType.CUSTOM &&
                    (component.inputPortCount != component.type.inputCount ||
                        component.outputPortCount != component.type.outputCount))
            ) {
                invalidCounts += component.id
                error(DiagnosticCode.INVALID_PORT_COUNT, "${name(component)}: неверное число портов",
                    "Число входов или выходов не соответствует типу компонента.", setOf(component.id))
            }
            if (component.type == GateType.CUSTOM) {
                val definition = component.customGateId?.let(circuit.customGates::get)
                val valid = definition != null &&
                    definition.inputIds.size == component.inputPortCount &&
                    definition.outputIds.size == component.outputPortCount &&
                    checkedInterfaces.getOrPut(component.customGateId.orEmpty()) {
                        val inner = CircuitIndex(definition.internalCircuit)
                        definition.inputIds.distinct().size == definition.inputIds.size &&
                            definition.outputIds.distinct().size == definition.outputIds.size &&
                            definition.inputIds.all { inner.component(it)?.type == GateType.INPUT } &&
                            definition.outputIds.all { inner.component(it)?.type == GateType.OUTPUT }
                    }
                if (!valid) {
                    invalidCustom += component.id
                    error(DiagnosticCode.INVALID_CUSTOM_BLOCK, "${name(component)}: нарушен интерфейс блока",
                        "Проверьте определение блока, число портов и соответствие внутренних Входов и Выходов.",
                        setOf(component.id))
                }
            }
        }

        val validWires = mutableListOf<Wire>()
        val seenWireIds = mutableSetOf<String>()
        circuit.wires.forEach { wire ->
            val from = components[wire.fromComponentId]
            val to = components[wire.toComponentId]
            val ends = listOfNotNull(from?.id, to?.id).toSet()
            if (!seenWireIds.add(wire.id)) {
                error(DiagnosticCode.DUPLICATE_WIRE_ID, "Повторяется идентификатор провода",
                    "Несколько проводов имеют ID «${wire.id}».", ends, setOf(wire.id))
            }
            if (from == null || to == null) {
                error(DiagnosticCode.MISSING_ENDPOINT, "Провод с отсутствующим компонентом",
                    "Соединение «${wire.id}» ссылается на отсутствующий источник или приёмник.",
                    ends, setOf(wire.id))
            } else if (wire.fromOutputIndex !in 0 until from.outputPortCount ||
                wire.toInputIndex !in 0 until to.inputPortCount
            ) {
                error(DiagnosticCode.INVALID_PORT, "${name(from)} → ${name(to)}: неверный порт",
                    "Проверьте индексы портов соединения (выход ${wire.fromOutputIndex + 1}, вход ${wire.toInputIndex + 1}).",
                    ends, setOf(wire.id))
            } else if (from.id !in invalidCounts && to.id !in invalidCounts &&
                from.id !in invalidCustom && to.id !in invalidCustom
            ) {
                validWires += wire
            }
        }

        val incoming = validWires.groupBy { it.toComponentId }
        val outgoing = validWires.groupBy { it.fromComponentId }

        for (component in components.values) {
            if (component.id in invalidCounts || component.id in invalidCustom) continue
            val inputs = incoming[component.id].orEmpty()
            val outputs = outgoing[component.id].orEmpty()
            val connected = inputs.groupBy { it.toInputIndex }
            for ((port, connections) in connected) {
                if (connections.size <= 1) continue
                val distinctSources = connections.map { it.fromComponentId to it.fromOutputIndex }.distinct().size
                error(DiagnosticCode.MULTIPLE_CONNECTIONS, "${name(component)}: несколько проводов на один вход",
                    "Порт ${portName(component, port)}: " +
                        if (distinctSources > 1)
                            "подключены разные источники; симулятор использует первое соединение."
                        else
                            "дублируется соединение; оставьте один провод.",
                    (connections.map { it.fromComponentId } + component.id).toSet(),
                    connections.map { it.id }.toSet())
            }
            if (inputs.isEmpty() && outputs.isEmpty()) {
                warning(DiagnosticCode.ISOLATED_COMPONENT, "${name(component)}: изолированный компонент",
                    "Нет ни одного корректного соединения.", setOf(component.id))
            }
            val missingCount = component.inputPortCount - connected.size
            if (missingCount > 0) {
                // Для удобства чтения отчета выводится не более восьми портов.
                val missing = (0 until component.inputPortCount).asSequence()
                    .filter { it !in connected }.take(8).map { portName(component, it) }.toList()
                val remainder = missingCount - missing.size
                warning(DiagnosticCode.UNCONNECTED_INPUTS, "${name(component)}: неподключённые входы",
                    "Не подключены: ${missing.joinToString()}" +
                        (if (remainder > 0) " и ещё $remainder" else "") +
                        ". Симулятор подставляет 0; если это задумано, предупреждение можно оставить.",
                    setOf(component.id))
            }
            if (component.outputPortCount > 0 && outputs.isEmpty() && inputs.isNotEmpty()) {
                warning(DiagnosticCode.UNUSED_OUTPUTS, "${name(component)}: выходы не используются",
                    "Ни один выход не подключён к другому компоненту.", setOf(component.id))
            }
        }

        // Связи через элементы памяти не образуют чисто комбинационную обратную связь.
        val combinationalIds = components.values.filter {
            it.id !in invalidCounts && it.id !in invalidCustom && !it.type.isMemory()
        }.map { it.id }.toSet()
        val combinationalWires = validWires.filter {
            it.fromComponentId in combinationalIds && it.toComponentId in combinationalIds
        }
        for (cycle in feedbackGroups(combinationalIds, combinationalWires)) {
            val labels = cycle.ids.take(5).mapNotNull { components[it]?.let(::name) }
            val summary = labels.joinToString(", ") + if (cycle.ids.size > 5) ", …" else ""
            warning(DiagnosticCode.COMBINATIONAL_FEEDBACK, "Потенциальная обратная связь",
                "Замкнутая группа: $summary. Может быть намеренной памятью или причиной нестабильности; " +
                    "проверьте симуляцию (особенно если в группе есть пользовательский блок).",
                cycle.ids, cycle.wires)
        }
        // В пределах каждого уровня серьезности сохраняется порядок формирования сообщений.
        return issues.filter { it.severity == DiagnosticSeverity.ERROR } +
            issues.filter { it.severity == DiagnosticSeverity.WARNING }
    }

    private fun name(component: Component): String = component.label.ifBlank { component.type.label }

    private fun portName(component: Component, index: Int): String {
        val names = when (component.type) {
            GateType.T_TRIGGER -> listOf("T", "C")
            GateType.JK_TRIGGER -> listOf("J", "K", "C")
            GateType.D_TRIGGER -> listOf("D", "C")
            GateType.SR_TRIGGER -> listOf("S", "R")
            GateType.MUX -> listOf("D0", "D1", "Sel")
            GateType.HALF_ADDER -> listOf("A", "B")
            GateType.FULL_ADDER -> listOf("A", "B", "Cin")
            else -> emptyList()
        }
        return names.getOrNull(index) ?: "№${index + 1}"
    }

    private fun GateType.isMemory() =
        this == GateType.D_TRIGGER || this == GateType.SR_TRIGGER ||
            this == GateType.JK_TRIGGER || this == GateType.T_TRIGGER

    private data class FeedbackGroup(val ids: Set<String>, val wires: Set<String>)
    private data class Frame(val id: String, val neighbours: Iterator<String>)

    /** Итерационный алгоритм Косарайю формирует одно сообщение на каждую циклическую сильно связную компоненту. Сложность линейна по числу вершин и ребер. */
    private fun feedbackGroups(ids: Set<String>, wires: List<Wire>): List<FeedbackGroup> {
        val from = wires.groupBy { it.fromComponentId }
        val to = wires.groupBy { it.toComponentId }
        val seen = mutableSetOf<String>()
        val order = mutableListOf<String>()
        for (root in ids) {
            if (!seen.add(root)) continue
            val stack = ArrayDeque<Frame>()
            stack.addLast(Frame(root, from[root].orEmpty().map { it.toComponentId }.iterator()))
            while (stack.isNotEmpty()) {
                val frame = stack.last()
                if (frame.neighbours.hasNext()) {
                    val next = frame.neighbours.next()
                    if (seen.add(next)) {
                        stack.addLast(Frame(next, from[next].orEmpty().map { it.toComponentId }.iterator()))
                    }
                } else {
                    order += stack.removeLast().id
                }
            }
        }
        seen.clear()
        val result = mutableListOf<FeedbackGroup>()
        for (root in order.asReversed()) {
            if (!seen.add(root)) continue
            val group = linkedSetOf(root)
            val stack = ArrayDeque<String>()
            stack.addLast(root)
            while (stack.isNotEmpty()) {
                for (wire in to[stack.removeLast()].orEmpty()) {
                    if (seen.add(wire.fromComponentId)) {
                        group += wire.fromComponentId
                        stack.addLast(wire.fromComponentId)
                    }
                }
            }
            val internal = group.flatMap { from[it].orEmpty() }
                .filter { it.toComponentId in group }
            if (group.size > 1 || internal.any { it.fromComponentId == it.toComponentId }) {
                result += FeedbackGroup(group, internal.map { it.id }.toSet())
            }
        }
        return result
    }
}
