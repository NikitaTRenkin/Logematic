package com.example.logematic.data

import android.content.Context
import android.util.Log

/** Прогресс обучения хранится отдельно от библиотеки схем. */
internal class LessonProgressStore(context: Context) {
    private val preferences = context.getSharedPreferences("lesson_progress", Context.MODE_PRIVATE)
    private var readFailed = false
    private val key = "completed_ids_v1"

    fun load(): Set<String> = try {
        preferences.getStringSet(key, emptySet()).orEmpty().toSet()
            .intersect(Lessons.all.map { it.id }.toSet())
    } catch (e: Exception) {
        readFailed = true
        Log.e("LessonProgressStore", "Cannot read lesson progress", e)
        emptySet()
    }

    /** Сохранение выполняется асинхронно. В настройки передается копия множества. */
    fun save(completed: Set<String>): Boolean {
        if (readFailed) return false
        return try {
            preferences.edit().putStringSet(key, completed.toSet()).apply()
            true
        } catch (e: Exception) {
            Log.e("LessonProgressStore", "Cannot save lesson progress", e)
            false
        }
    }
}
