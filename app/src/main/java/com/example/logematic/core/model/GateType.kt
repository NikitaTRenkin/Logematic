package com.example.logematic.core.model

enum class GateType(
    val label: String,
    val inputCount: Int,
    val outputCount: Int,
) {
    INPUT("Input", 0, 1),
    CLOCK("Clock", 0, 1),
    OUTPUT("Output", 1, 0),
    AND("AND", 2, 1),
    OR("OR", 2, 1),
    NOT("NOT", 1, 1),
    NAND("NAND", 2, 1),
    NOR("NOR", 2, 1),
    XOR("XOR", 2, 1),
    XNOR("XNOR", 2, 1),
    D_TRIGGER("D-Latch", 2, 1),
    SR_TRIGGER("SR-Latch", 2, 1),
    JK_TRIGGER("JK-FF", 3, 1),
    T_TRIGGER("T-FF", 2, 1),
    MUX("MUX", 3, 1),
    HALF_ADDER("Half-Add", 2, 2),
    FULL_ADDER("Full-Add", 3, 2),
    SEVEN_SEGMENT("7-Seg", 4, 0),
    BUZZER("Buzzer", 1, 0),
    CUSTOM("Custom", 0, 0);

    val isSource: Boolean get() = this == INPUT || this == CLOCK
    val isSink: Boolean get() = this == OUTPUT
}