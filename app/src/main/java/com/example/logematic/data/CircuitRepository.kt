package com.example.logematic.data

import android.content.Context
import android.util.Log
import com.example.logematic.core.model.Circuit
import com.example.logematic.data.db.LibraryStorage
import com.example.logematic.data.db.LogematicDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Очередь записи общая для приложения и продолжает работу при закрытии экрана. */
internal class CircuitRepository private constructor(private val context: Context) {
    private val storage by lazy { LibraryStorage(LogematicDatabase.open(context)) }
    private val opening = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = Channel<LibrarySnapshot>(Channel.CONFLATED)
    private val error = MutableStateFlow<String?>(null)
    val storageError = error.asStateFlow()

    @Volatile private var latest: LibrarySnapshot? = null

    suspend fun open(initial: Circuit): LibrarySnapshot = opening.withLock {
        latest?.let { return@withLock it }
        val loaded = withContext(Dispatchers.IO) {
            storage.open { LegacyImport(context).read(initial) }
        }
        latest = loaded
        scope.launch { writeSnapshots(loaded) }
        loaded
    }

    // Каждый снимок содержит всю библиотеку и прогресс, поэтому промежуточные события можно объединять.
    @Synchronized
    fun saveLibrary(library: CircuitLibrary) {
        enqueue(checkNotNull(latest).copy(library = library))
    }

    @Synchronized
    fun markCompleted(id: String) {
        val current = checkNotNull(latest)
        enqueue(current.copy(completed = current.completed + id))
    }

    @Synchronized
    fun retrySave() {
        enqueue(checkNotNull(latest))
    }

    private fun enqueue(snapshot: LibrarySnapshot) {
        latest = snapshot
        pending.trySend(snapshot).getOrThrow()
    }

    private suspend fun writeSnapshots(initial: LibrarySnapshot) {
        var committed = initial
        for (next in pending) {
            try {
                storage.save(committed, next)
                committed = next
                error.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CircuitRepository", "Не удалось записать изменения", e)
                error.value = "Изменения пока хранятся только в памяти. Повторите сохранение."
            }
        }
    }

    companion object {
        @Volatile private var instance: CircuitRepository? = null

        fun get(context: Context): CircuitRepository =
            instance ?: synchronized(this) {
                instance ?: CircuitRepository(context.applicationContext).also { instance = it }
            }
    }
}
