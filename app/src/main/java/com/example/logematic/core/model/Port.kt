package com.example.logematic.core.model

/**
 * Порт используется при отображении и моделировании схемы.
 * В файл схемы порт не записывается.
 */
data class Port(
    val componentId: String,
    val index: Int,
    val direction: Direction,
) {
    enum class Direction { INPUT, OUTPUT }
}