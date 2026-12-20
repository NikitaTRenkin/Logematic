package com.example.logematic.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Circuit(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled",
    val components: List<Component> = emptyList(),
    val wires: List<Wire> = emptyList(),
    val customGates: Map<String, CustomGateDef> = emptyMap(), // Определения пользовательских блоков.
) {

    fun addComponent(component: Component): Circuit =
        copy(components = components + component)

    fun updateComponent(
        componentId: String,
        transform: (Component) -> Component,
    ): Circuit = copy(
        components = components.map { if (it.id == componentId) transform(it) else it },
    )

    fun removeComponent(componentId: String): Circuit = copy(
        components = components.filterNot { it.id == componentId },
        wires = wires.filterNot {
            it.fromComponentId == componentId || it.toComponentId == componentId
        },
    )

    fun addWire(wire: Wire): Circuit = copy(wires = wires + wire)

    fun removeWire(wireId: String): Circuit =
        copy(wires = wires.filterNot { it.id == wireId })

    fun wiresInto(componentId: String, inputIndex: Int): List<Wire> =
        wires.filter { it.toComponentId == componentId && it.toInputIndex == inputIndex }

    fun wireFrom(componentId: String, outputIndex: Int = 0): Wire? =
        wires.firstOrNull {
            it.fromComponentId == componentId && it.fromOutputIndex == outputIndex
        }

    fun component(id: String): Component? = components.firstOrNull { it.id == id }

    // Добавление определения пользовательского блока.
    fun addCustomGate(def: CustomGateDef): Circuit = copy(
        customGates = customGates + (def.id to def)
    )
}