package com.example.logematic.core.model

/** Таблицы поиска для одного неизменяемого состояния схемы. */
class CircuitIndex(circuit: Circuit) {
    private val components = buildMap<String, Component> {
        circuit.components.forEach { if (!containsKey(it.id)) put(it.id, it) }
    }
    private val inputs = buildMap<Pair<String, Int>, Wire> {
        circuit.wires.forEach {
            val key = it.toComponentId to it.toInputIndex
            if (!containsKey(key)) put(key, it)
        }
    }

    fun component(id: String): Component? = components[id]

    fun incomingWire(componentId: String, inputIndex: Int): Wire? =
        inputs[componentId to inputIndex]
}
