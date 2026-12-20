package com.example.logematic.core.model

import kotlinx.serialization.Serializable

@Serializable
data class CustomGateDef(
    val id: String,
    val name: String,
    val inputIds: List<String>,
    val outputIds: List<String>,
    val internalCircuit: Circuit
)