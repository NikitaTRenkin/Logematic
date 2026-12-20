package com.example.logematic.core.model

import kotlinx.serialization.Serializable

/**
 * Соединяет выход одного компонента со входом другого.
 *
 * @param fromOutputIndex индекс выходного порта источника.
 * @param toInputIndex индекс входного порта приемника, начиная с нуля.
 */
@Serializable
data class Wire(
    val id: String,
    val fromComponentId: String,
    val fromOutputIndex: Int = 0,
    val toComponentId: String,
    val toInputIndex: Int,
)