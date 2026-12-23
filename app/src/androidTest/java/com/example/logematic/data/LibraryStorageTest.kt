package com.example.logematic.data

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import com.example.logematic.data.db.LibraryStorage
import com.example.logematic.data.db.LogematicDatabase
import java.io.File
import java.util.UUID
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryStorageTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "test-${UUID.randomUUID()}.db"
    private val directory by lazy { File(context.cacheDir, dbName).also { it.mkdirs() } }
    private lateinit var db: LogematicDatabase
    private lateinit var store: LibraryStorage
    private val initial = Circuit(id = "default", name = "Новая схема")

    @Before
    fun start() {
        db = Room.databaseBuilder(context, LogematicDatabase::class.java, dbName).build()
        store = LibraryStorage(db)
    }

    @After
    fun stop() {
        db.close()
        context.deleteDatabase(dbName)
        directory.deleteRecursively()
    }

    private fun reopen(): LibrarySnapshot {
        db.close()
        start()
        return store.open { error("Повторный импорт") }
    }

    private fun sample(): Circuit {
        val inner = CircuitPresets.all.first { it.id == "half_adder" }.build()
        val inputs = inner.components.filter { it.type == GateType.INPUT }.map { it.id }
        val outputs = inner.components.filter { it.type == GateType.OUTPUT }.map { it.id }
        val gate = CustomGateDef("half", "Блок", inputs, outputs, inner)
        return Circuit(
            id = "a", name = "Пример",
            components = listOf(
                Component("x", GateType.INPUT, x = 7.5f, label = "Вход", inputState = true),
                Component("g", GateType.CUSTOM, rotation = 90, customGateId = "half",
                    dynamicInputCount = 2, dynamicOutputCount = 2),
                Component("out", GateType.OUTPUT, y = -1.5f)
            ),
            wires = listOf(Wire("w1", "x", 0, "g", 1), Wire("w2", "g", 1, "out", 0)),
            customGates = mapOf("half" to gate)
        )
    }

    private fun snapshot(vararg circuits: Circuit, selected: String = circuits.first().id) =
        LibrarySnapshot(CircuitLibrary(selected, circuits.map { StoredCircuit(it, 45L) }), setOf("and"))

    @Test
    fun firstLaunchAndRestart() {
        val first = store.open { LegacyImport(directory) { emptySet() }.read(initial) }
        assertEquals(initial, first.library.circuits.single().circuit)
        assertEquals(first, reopen())
    }

    @Test
    fun importsLibraryProgressAndBlocksOnlyOnce() {
        val a = sample()
        val b = a.copy(id = "b", name = "Копия")
        val expected = snapshot(a, b, selected = "b")
        val file = File(directory, "circuits_library.json")
        val text = CircuitJson.encodeLibrary(expected.library)
        file.writeText(text)
        val loaded = store.open { LegacyImport(directory) { setOf("and") }.read(initial) }
        assertEquals(expected, loaded)
        assertEquals(text, file.readText())
        assertEquals(6, db.libraryDao().components().size)
        assertEquals(4, db.libraryDao().wires().size)
        assertEquals(2, db.libraryDao().gates().size)
        val next = snapshot(a).copy(completed = setOf("and", "not"))
        store.save(loaded, next)
        assertEquals(next, reopen())
        assertEquals(1, db.libraryDao().gates().size)
        assertEquals(3, db.libraryDao().components().size)
        assertEquals(2, db.libraryDao().wires().size)
    }

    @Test
    fun readsSingleLegacyCircuit() {
        val a = sample()
        val file = File(directory, "saved_circuit.json")
        file.writeText(CircuitJson.encode(a))
        val first = store.open { LegacyImport(directory) { emptySet() }.read(initial) }
        assertEquals(a, first.library.circuits.single().circuit)
        assertTrue(file.exists())
        assertEquals(first, reopen())
    }

    @Test
    fun brokenFileIsNotOverwrittenAndCanBeRetried() {
        val file = File(directory, "circuits_library.json")
        file.writeText("{")
        val legacy = LegacyImport(directory) { emptySet() }
        assertTrue(runCatching { store.open { legacy.read(initial) } }.isFailure)
        assertNull(db.libraryDao().state())
        assertTrue(db.libraryDao().circuits().isEmpty())
        assertEquals("{", file.readText())
        val expected = snapshot(sample()).copy(completed = emptySet())
        file.writeText(CircuitJson.encodeLibrary(expected.library))
        assertEquals(expected, store.open { legacy.read(initial) })
    }

    @Test
    fun editsReorderAndRemovePartsWithoutChangingCopy() {
        val a = sample()
        val b = a.copy(id = "b")
        val old = store.open { snapshot(a, b) }
        val edited = a.removeComponent("g").copy(name = "Изменено", customGates = emptyMap())
        val next = snapshot(b, edited, selected = "a")
        store.save(old, next)
        assertEquals(next, reopen())
        assertEquals(2, db.libraryDao().wires().size)
        assertEquals(1, db.libraryDao().gates().size)
        val fresh = snapshot(initial)
        store.save(next, fresh)
        assertEquals(fresh, reopen())
        assertTrue(db.libraryDao().components().isEmpty())
    }

    @Test
    fun changesExistingRowsAndKeepsOtherCircuitIntact() {
        val a = sample()
        val b = a.copy(id = "b")
        val old = store.open { snapshot(a, b) }
        val gate = a.customGates.getValue("half")
        val changed = a.updateComponent("x") { it.copy(x = 42f, inputState = false) }.copy(
            wires = listOf(a.wires.first().copy(toInputIndex = 0), a.wires.last()),
            customGates = mapOf("half" to gate.copy(name = "Новое имя"))
        )
        val next = snapshot(changed, b, selected = "b")
        store.save(old, next)
        val restored = reopen()
        assertEquals(next, restored)
        val exported = CircuitJson.encode(restored.library.circuits.first().circuit)
        assertEquals(changed, CircuitJson.decode(exported))
    }

    @Test
    fun failedWriteRollsBackBothLibraryAndProgress() {
        val old = store.open { snapshot(sample()) }
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER stop_save BEFORE INSERT ON lesson_progress " +
                "BEGIN SELECT RAISE(ABORT, 'test'); END"
        )
        val next = snapshot(initial).copy(completed = old.completed + "not")
        assertTrue(runCatching { store.save(old, next) }.isFailure)
        assertEquals(old, reopen())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER stop_save")
        store.save(old, next)
        assertEquals(next, reopen())
    }
}
