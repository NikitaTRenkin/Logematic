package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import kotlinx.serialization.Serializable

@Serializable
data class StoredCircuit(
    val circuit: Circuit,
    val updatedAt: Long = 0L
)

@Serializable
data class CircuitLibrary(
    val currentCircuitId: String,
    val circuits: List<StoredCircuit>
)

data class CircuitSummary(
    val id: String,
    val name: String,
    val componentCount: Int,
    val updatedAt: Long
)