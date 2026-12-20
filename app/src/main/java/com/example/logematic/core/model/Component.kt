package com.example.logematic.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Component(
    val id: String,
    val type: GateType,
    val x: Float = 0f,
    val y: Float = 0f,
    val label: String = "",
    val inputState: Boolean = false,
    val rotation: Int = 0,
    val customGateId: String? = null,    // Идентификатор определения пользовательского блока.
    val dynamicInputCount: Int? = null,  // Число входов пользовательского блока.
    val dynamicOutputCount: Int? = null, // Число выходов пользовательского блока.
) {
    val inputPortCount: Int get() = dynamicInputCount ?: type.inputCount
    val outputPortCount: Int get() = dynamicOutputCount ?: type.outputCount
}