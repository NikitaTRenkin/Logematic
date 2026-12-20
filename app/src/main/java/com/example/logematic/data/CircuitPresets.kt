package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire

data class CircuitPreset(
    val id: String,
    val name: String,
    val description: String,
    val build: () -> Circuit,
)

object CircuitPresets {

    val all: List<CircuitPreset> = listOf(
        CircuitPreset(
            id = "half_adder",
            name = "Полусумматор",
            description = "2 входа → Сумма (XOR) и Перенос (AND)",
            build = ::halfAdder
        ),
        CircuitPreset(
            id = "full_adder",
            name = "Полный сумматор",
            description = "3 входа (A, B, Cin) → Сумма и Перенос",
            build = ::fullAdder
        ),
        CircuitPreset(
            id = "sr_latch",
            name = "SR-защёлка",
            description = "Set / Reset, хранит состояние",
            build = ::srLatch
        ),
        CircuitPreset(
            id = "t_counter",
            name = "T-счётчик",
            description = "T-триггер с тактом — делитель частоты на 2",
            build = ::tCounter
        ),
        CircuitPreset(
            id = "jk_trigger",
            name = "JK-триггер",
            description = "J, K, C — универсальный триггер",
            build = ::jkTrigger
        ),
        CircuitPreset(
            id = "mux",
            name = "Мультиплексор 2:1",
            description = "Выбор одного из двух входов по Sel",
            build = ::muxSwitch
        )
    )

    private fun halfAdder(): Circuit = Circuit(
        name = "Полусумматор",
        components = listOf(
            Component("in_a", GateType.INPUT, x = 120f, y = 120f, label = "A"),
            Component("in_b", GateType.INPUT, x = 120f, y = 312f, label = "B"),
            Component("xor1", GateType.XOR, x = 408f, y = 168f),
            Component("and1", GateType.AND, x = 408f, y = 408f),
            Component("out_sum", GateType.OUTPUT, x = 696f, y = 168f, label = "Sum"),
            Component("out_carry", GateType.OUTPUT, x = 696f, y = 408f, label = "Carry")
        ),
        wires = listOf(
            Wire("w1", "in_a", 0, "xor1", 0),
            Wire("w2", "in_b", 0, "xor1", 1),
            Wire("w3", "xor1", 0, "out_sum", 0),
            Wire("w4", "in_a", 0, "and1", 0),
            Wire("w5", "in_b", 0, "and1", 1),
            Wire("w6", "and1", 0, "out_carry", 0)
        )
    )

    private fun fullAdder(): Circuit = Circuit(
        name = "Полный сумматор",
        components = listOf(
            Component("in_a", GateType.INPUT, x = 72f, y = 72f, label = "A"),
            Component("in_b", GateType.INPUT, x = 72f, y = 216f, label = "B"),
            Component("in_cin", GateType.INPUT, x = 72f, y = 360f, label = "Cin"),

            Component("xor1", GateType.XOR, x = 264f, y = 72f),
            Component("and1", GateType.AND, x = 264f, y = 312f),
            Component("xor2", GateType.XOR, x = 456f, y = 168f),
            Component("and2", GateType.AND, x = 456f, y = 456f),
            Component("or1", GateType.OR, x = 648f, y = 408f),

            Component("out_sum", GateType.OUTPUT, x = 792f, y = 168f, label = "Sum"),
            Component("out_cout", GateType.OUTPUT, x = 792f, y = 456f, label = "Cout")
        ),
        wires = listOf(
            Wire("w1", "in_a", 0, "xor1", 0),
            Wire("w2", "in_b", 0, "xor1", 1),
            Wire("w3", "xor1", 0, "xor2", 0),
            Wire("w4", "in_cin", 0, "xor2", 1),
            Wire("w5", "xor2", 0, "out_sum", 0),

            Wire("w6", "in_a", 0, "and1", 0),
            Wire("w7", "in_b", 0, "and1", 1),
            Wire("w8", "xor1", 0, "and2", 0),
            Wire("w9", "in_cin", 0, "and2", 1),

            Wire("w10", "and1", 0, "or1", 0),
            Wire("w11", "and2", 0, "or1", 1),
            Wire("w12", "or1", 0, "out_cout", 0)
        )
    )

    private fun srLatch(): Circuit = Circuit(
        name = "SR-защёлка",
        components = listOf(
            Component("in_s", GateType.INPUT, x = 120f, y = 120f, label = "S"),
            Component("in_r", GateType.INPUT, x = 120f, y = 312f, label = "R"),
            Component("sr1", GateType.SR_TRIGGER, x = 408f, y = 216f),
            Component("out_q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "in_s", 0, "sr1", 0),
            Wire("w2", "in_r", 0, "sr1", 1),
            Wire("w3", "sr1", 0, "out_q", 0)
        )
    )

    private fun tCounter(): Circuit = Circuit(
        name = "T-счётчик",
        components = listOf(
            Component("in_t", GateType.INPUT, x = 120f, y = 120f, label = "T", inputState = true),
            Component("clk", GateType.CLOCK, x = 120f, y = 312f, label = "C"),
            Component("t1", GateType.T_TRIGGER, x = 408f, y = 216f),
            Component("out_q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "in_t", 0, "t1", 0),
            Wire("w2", "clk", 0, "t1", 1),
            Wire("w3", "t1", 0, "out_q", 0)
        )
    )

    private fun jkTrigger(): Circuit = Circuit(
        name = "JK-триггер",
        components = listOf(
            Component("in_j", GateType.INPUT, x = 120f, y = 96f, label = "J"),
            Component("in_k", GateType.INPUT, x = 120f, y = 240f, label = "K"),
            Component("clk", GateType.CLOCK, x = 120f, y = 384f, label = "C"),
            Component("jk1", GateType.JK_TRIGGER, x = 408f, y = 216f),
            Component("out_q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "in_j", 0, "jk1", 0),
            Wire("w2", "in_k", 0, "jk1", 1),
            Wire("w3", "clk", 0, "jk1", 2),
            Wire("w4", "jk1", 0, "out_q", 0)
        )
    )

    private fun muxSwitch(): Circuit = Circuit(
        name = "Мультиплексор",
        components = listOf(
            Component("in_a", GateType.INPUT, x = 120f, y = 96f, label = "A", inputState = true),
            Component("in_b", GateType.INPUT, x = 120f, y = 240f, label = "B"),
            Component("in_sel", GateType.INPUT, x = 120f, y = 384f, label = "Sel"),
            Component("mux1", GateType.MUX, x = 408f, y = 216f),
            Component("out_q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "in_a", 0, "mux1", 0),
            Wire("w2", "in_b", 0, "mux1", 1),
            Wire("w3", "in_sel", 0, "mux1", 2),
            Wire("w4", "mux1", 0, "out_q", 0)
        )
    )
}