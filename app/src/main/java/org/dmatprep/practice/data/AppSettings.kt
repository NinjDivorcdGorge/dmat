package org.dmatprep.practice.data

import android.content.Context
import org.dmatprep.practice.domain.Course
import java.time.LocalTime

enum class ColorMode(val title: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark"), PITCH_BLACK("Pitch black");

    fun isDark(systemDark: Boolean) = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK, PITCH_BLACK -> true
    }
}

data class Settings(
    val name: String = "",
    val onboarded: Boolean = false,
    val course: Course = Course.FIGURES,
    val color: ColorMode = ColorMode.SYSTEM,
    val reducedMotion: Boolean = false,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val reminder: LocalTime? = null
)

class AppSettings(context: Context) {
    private val store = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)

    fun read(): Settings = Settings(
        name = store.getString("name", "").orEmpty(),
        onboarded = store.getBoolean("onboarded", false),
        course = Course.entries.find { it.name == store.getString("course", "") } ?: Course.FIGURES,
        color = ColorMode.entries.find { it.name == store.getString("color", "") } ?: ColorMode.SYSTEM,
        reducedMotion = store.getBoolean("reducedMotion", false),
        sound = store.getBoolean("sound", true),
        haptics = store.getBoolean("haptics", true),
        reminder = store.getString("reminder", null)?.let(LocalTime::parse)
    )

    fun save(settings: Settings) {
        store.edit()
            .putString("name", settings.name)
            .putBoolean("onboarded", settings.onboarded)
            .putString("course", settings.course.name)
            .putString("color", settings.color.name)
            .putBoolean("reducedMotion", settings.reducedMotion)
            .putBoolean("sound", settings.sound)
            .putBoolean("haptics", settings.haptics)
            .putString("reminder", settings.reminder?.toString())
            .apply()
    }
}
