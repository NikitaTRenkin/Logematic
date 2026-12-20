package com.example.logematic.data

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire

data class LessonCase(
    val scenario: String,
    val expected: String,
    val actual: String,
    val passed: Boolean,
)

sealed class LessonCheckResult {
    abstract val message: String
    abstract val cases: List<LessonCase>

    data class Success(
        override val message: String,
        override val cases: List<LessonCase> = emptyList(),
    ) : LessonCheckResult()

    data class Failure(
        override val message: String,
        override val cases: List<LessonCase> = emptyList(),
    ) : LessonCheckResult()
}

enum class LessonDifficulty(val label: String) {
    BASIC("Базовый"), INTERMEDIATE("Средний"), ADVANCED("Продвинутый")
}

data class Lesson(
    val id: String,
    val title: String,
    val description: String,
    val steps: List<String>,
    val exampleBuilder: (() -> Circuit)? = null,
    val difficulty: LessonDifficulty = LessonDifficulty.BASIC,
    val validator: (Circuit) -> LessonCheckResult
)

object Lessons {

    val all: List<Lesson> = listOf(
        Lesson(
            id = "basics",
            title = "1. Знакомство с холстом",
            description = "Соедините один Вход с одним Выходом. На выходе Q должно быть значение A.",
            steps = listOf(
                "В палитре слева выберите «Вход» и коснитесь холста.",
                "Выберите «Выход» и поставьте его правее входа.",
                "Коснитесь выходного порта у «Вход».",
                "Коснитесь входного порта у «Выход» — появится провод.",
                "Нажмите «Проверить»."
            ),
            exampleBuilder = ::basicsExample,
            validator = LessonValidator::validateBasics
        ),
        Lesson(
            id = "and",
            title = "2. Вентиль AND",
            description = "Постройте AND с двумя входами и одним выходом. Q=1 только при A=B=1.",
            steps = listOf(
                "Поставьте два «Вход» (назовите A и B).",
                "Поставьте «AND» и «Выход».",
                "Соедините A и B с двумя входами AND, а выход AND — с «Выход».",
                "Нажмите «Проверить» — валидатор прогонит все 4 комбинации."
            ),
            exampleBuilder = ::andExample,
            validator = LessonValidator::validateAnd
        ),
        Lesson(
            id = "not",
            title = "3. Инвертор NOT",
            description = "Постройте инвертор с одним входом и одним выходом: Q = НЕ A.",
            steps = listOf(
                "Поставьте «Вход», «NOT» и «Выход».",
                "Соедините: Вход → NOT → Выход.",
                "Нажмите «Проверить»."
            ),
            exampleBuilder = ::notExample,
            validator = LessonValidator::validateNot
        ),
        Lesson(
            id = "half_adder",
            title = "4. Полусумматор",
            description = "Сложите два бита. Назовите выходы Sum (сумма) и Carry (перенос).",
            difficulty = LessonDifficulty.INTERMEDIATE,
            steps = listOf(
                "Поставьте два «Вход» (A, B).",
                "Поставьте «XOR» и «AND».",
                "Поставьте два «Выхода» (Sum и Carry).",
                "Соедините: A, B → XOR → Sum; A, B → AND → Carry.",
                "Нажмите «Проверить» — проверяются все 4 комбинации."
            ),
            exampleBuilder = ::halfAdderExample,
            validator = LessonValidator::validateHalfAdder
        ),
        Lesson(
            id = "d_latch",
            title = "5. Память: D-защёлка",
            description = "D-Latch следует за D при C=1 и хранит Q при C=0.",
            difficulty = LessonDifficulty.INTERMEDIATE,
            steps = listOf(
                "Поставьте «Вход» (D), «Такт» (C), «D-Latch» и «Выход» (Q).",
                "Соедините: D → верхний вход D-Latch, C → нижний вход D-Latch, выход D-Latch → Q.",
                "Нажмите «Пуск» и «Шаг» несколько раз, наблюдая, как сохраняется состояние.",
                "Нажмите «Проверить»."
            ),
            exampleBuilder = ::dLatchExample,
            validator = LessonValidator::validateDLatch
        ),
        Lesson(
            id = "t_counter",
            title = "6. Счётчик на T-триггере",
            description = "Соберите T-FF: при T=1 переключение Q на переднем фронте C, при T=0 — хранение.",
            difficulty = LessonDifficulty.INTERMEDIATE,
            steps = listOf(
                "Добавьте «Вход» (T), «Такт» (C), T-FF и Выход (Q).",
                "Подайте T на верхний вход, C — на нижний. Выход T-FF соедините с Q.",
                "Включите симуляцию, установите T=1 и проверьте смену Q на переднем фронте.",
                "Установите T=0 и убедитесь, что Q сохраняется. Нажмите «Проверить»."
            ),
            exampleBuilder = ::tCounterExample,
            validator = LessonValidator::validateTCounter
        ),
        Lesson(
            id = "mux",
            title = "7. Мультиплексор 2:1",
            description = "Выберите A при Sel=0 и B при Sel=1. Назовите входы A, B и Sel.",
            difficulty = LessonDifficulty.INTERMEDIATE,
            steps = listOf(
                "Поставьте три Входа и назовите их A, B, Sel. Добавьте Выход.",
                "Используйте MUX 2:1 или соберите его из логических элементов.",
                "При Sel=0 пропускается A, при Sel=1 — B.",
                "Проверка переберёт все восемь комбинаций."
            ),
            exampleBuilder = { presetExample("mux") },
            validator = LessonValidator::validateMux
        ),
        Lesson(
            id = "full_adder",
            title = "8. Полный сумматор",
            description = "Сложите A, B, Cin. Выходы Sum и Cout должны выдавать сумму и перенос.",
            difficulty = LessonDifficulty.ADVANCED,
            steps = listOf(
                "Добавьте три Входа A, B, Cin, два Выхода Sum и Cout.",
                "Sum равна A XOR B XOR Cin.",
                "Cout = (A AND B) OR (Cin AND (A XOR B)).",
                "Подойдут отдельные вентили или встроенный полный сумматор."
            ),
            exampleBuilder = { presetExample("full_adder") },
            validator = LessonValidator::validateFullAdder
        ),
        Lesson(
            id = "nand_xor",
            title = "9. XOR только на NAND",
            description = "Получите XOR двух битов, используя исключительно вентили NAND.",
            difficulty = LessonDifficulty.ADVANCED,
            steps = listOf(
                "Поставьте два Входа A, B и один Выход Q. Другие логические элементы, кроме NAND, запрещены.",
                "Вычислите N1 = NAND(A, B).",
                "Вычислите N2 = NAND(A, N1) и N3 = NAND(B, N1).",
                "Q = NAND(N2, N3). Число NAND не ограничено, если схема корректна."
            ),
            exampleBuilder = ::nandXorExample,
            validator = LessonValidator::validateNandXor
        ),
        Lesson(
            id = "jk_trigger",
            title = "10. Универсальный JK-триггер",
            description = "Соберите JK-FF: J,K=00 — хранение, 10 — установка, 01 — сброс, 11 — переключение.",
            difficulty = LessonDifficulty.ADVANCED,
            steps = listOf(
                "Добавьте Входы J, K, Такт C, JK-FF и Выход Q.",
                "Назовите два Входа J и K; подключите их к первому и второму портам JK-FF, C к третьему.",
                "Соедините выход триггера с Q. Изменяйте J и K при низком такте.",
                "Проверьте переключение только на переднем фронте C."
            ),
            exampleBuilder = { presetExample("jk_trigger") },
            validator = LessonValidator::validateJk
        )
    )

    fun byId(id: String): Lesson? = all.firstOrNull { it.id == id }

    // Примеры

    private fun basicsExample(): Circuit = Circuit(
        name = "Урок 1",
        components = listOf(
            Component("in", GateType.INPUT, x = 120f, y = 216f, label = "A"),
            Component("out", GateType.OUTPUT, x = 456f, y = 216f, label = "Q")
        ),
        wires = listOf(Wire("w1", "in", 0, "out", 0))
    )

    private fun andExample(): Circuit = Circuit(
        name = "Урок 2",
        components = listOf(
            Component("a", GateType.INPUT, x = 120f, y = 120f, label = "A"),
            Component("b", GateType.INPUT, x = 120f, y = 312f, label = "B"),
            Component("and1", GateType.AND, x = 408f, y = 216f),
            Component("q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "a", 0, "and1", 0),
            Wire("w2", "b", 0, "and1", 1),
            Wire("w3", "and1", 0, "q", 0)
        )
    )

    private fun notExample(): Circuit = Circuit(
        name = "Урок 3",
        components = listOf(
            Component("a", GateType.INPUT, x = 120f, y = 216f, label = "A"),
            Component("n", GateType.NOT, x = 408f, y = 216f),
            Component("q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "a", 0, "n", 0),
            Wire("w2", "n", 0, "q", 0)
        )
    )

    private fun halfAdderExample(): Circuit = Circuit(
        name = "Урок 4",
        components = listOf(
            Component("a", GateType.INPUT, x = 120f, y = 120f, label = "A"),
            Component("b", GateType.INPUT, x = 120f, y = 312f, label = "B"),
            Component("xor1", GateType.XOR, x = 408f, y = 168f),
            Component("and1", GateType.AND, x = 408f, y = 408f),
            Component("sum", GateType.OUTPUT, x = 696f, y = 168f, label = "Sum"),
            Component("carry", GateType.OUTPUT, x = 696f, y = 408f, label = "Carry")
        ),
        wires = listOf(
            Wire("w1", "a", 0, "xor1", 0),
            Wire("w2", "b", 0, "xor1", 1),
            Wire("w3", "xor1", 0, "sum", 0),
            Wire("w4", "a", 0, "and1", 0),
            Wire("w5", "b", 0, "and1", 1),
            Wire("w6", "and1", 0, "carry", 0)
        )
    )

    private fun dLatchExample(): Circuit = Circuit(
        name = "Урок 5",
        components = listOf(
            Component("d", GateType.INPUT, x = 120f, y = 120f, label = "D"),
            Component("c", GateType.CLOCK, x = 120f, y = 312f, label = "C"),
            Component("lat", GateType.D_TRIGGER, x = 408f, y = 216f),
            Component("q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "d", 0, "lat", 0),
            Wire("w2", "c", 0, "lat", 1),
            Wire("w3", "lat", 0, "q", 0)
        )
    )

    private fun tCounterExample(): Circuit = Circuit(
        name = "Урок 6",
        components = listOf(
            Component("t", GateType.INPUT, x = 120f, y = 120f, label = "T", inputState = true),
            Component("c", GateType.CLOCK, x = 120f, y = 312f, label = "C"),
            Component("tt", GateType.T_TRIGGER, x = 408f, y = 216f),
            Component("q", GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        ),
        wires = listOf(
            Wire("w1", "t", 0, "tt", 0),
            Wire("w2", "c", 0, "tt", 1),
            Wire("w3", "tt", 0, "q", 0)
        )
    )

    private fun presetExample(id: String): Circuit =
        CircuitPresets.all.first { it.id == id }.build()

    private fun nandXorExample(): Circuit = Circuit(
        name = "XOR на NAND",
        components = listOf(
            Component("a", GateType.INPUT, x = 48f, y = 96f, label = "A"),
            Component("b", GateType.INPUT, x = 48f, y = 360f, label = "B"),
            Component("n1", GateType.NAND, x = 264f, y = 216f, label = "N1"),
            Component("n2", GateType.NAND, x = 480f, y = 96f, label = "N2"),
            Component("n3", GateType.NAND, x = 480f, y = 360f, label = "N3"),
            Component("n4", GateType.NAND, x = 696f, y = 216f, label = "N4"),
            Component("q", GateType.OUTPUT, x = 912f, y = 216f, label = "Q"),
        ),
        wires = listOf(
            Wire("1", "a", 0, "n1", 0), Wire("2", "b", 0, "n1", 1),
            Wire("3", "a", 0, "n2", 0), Wire("4", "n1", 0, "n2", 1),
            Wire("5", "b", 0, "n3", 0), Wire("6", "n1", 0, "n3", 1),
            Wire("7", "n2", 0, "n4", 0), Wire("8", "n3", 0, "n4", 1),
            Wire("9", "n4", 0, "q", 0)
        )
    )
}
