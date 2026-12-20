package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object CircuitJson {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(circuit: Circuit): String = json.encodeToString(circuit)
    fun decode(text: String): Circuit = json.decodeFromString(text)

    fun encodeLibrary(library: CircuitLibrary): String = json.encodeToString(library)
    fun decodeLibrary(text: String): CircuitLibrary = json.decodeFromString(text)
}