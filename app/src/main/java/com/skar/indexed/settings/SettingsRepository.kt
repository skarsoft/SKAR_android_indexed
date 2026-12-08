package com.skar.indexed.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.skar.indexed.card.BLACK
import com.skar.indexed.card.PenTool
import com.skar.indexed.card.ShapeKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Remembered drawing tool settings. */
data class ToolPrefs(
    val penTool: PenTool = PenTool.PEN,
    val penColor: Int = BLACK,
    val penWidth: Float = 3f,
    val highlighterColor: Int = 0xFFFFEB3B.toInt(),
    val highlighterWidth: Float = 16f,
    val shapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val shapeStrokeColor: Int = BLACK,
    val shapeStrokeWidth: Float = 3f,
    val shapeFillColor: Int = 0,
    val recentColors: List<Int> = emptyList(),
)

/** Puts [color] first, without duplicates, keeping at most [max]. */
fun pushRecent(list: List<Int>, color: Int, max: Int = 8): List<Int> =
    (listOf(color) + list.filter { it != color }).take(max)

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val store: DataStore<Preferences>) {

    constructor(context: Context) : this(context.settingsDataStore)

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val SHUFFLE = booleanPreferencesKey("test_shuffle")
        val PEN_TOOL = stringPreferencesKey("pen_tool")
        val PEN_COLOR = intPreferencesKey("pen_color")
        val PEN_WIDTH = floatPreferencesKey("pen_width")
        val HL_COLOR = intPreferencesKey("highlighter_color")
        val HL_WIDTH = floatPreferencesKey("highlighter_width")
        val SHAPE_KIND = stringPreferencesKey("shape_kind")
        val SHAPE_STROKE = intPreferencesKey("shape_stroke_color")
        val SHAPE_WIDTH = floatPreferencesKey("shape_stroke_width")
        val SHAPE_FILL = intPreferencesKey("shape_fill_color")
        val RECENT = stringPreferencesKey("recent_colors")
    }

    private val prefs: Flow<Preferences> = store.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val themeMode: Flow<ThemeMode> = prefs.map { p ->
        p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }.distinctUntilChanged()

    val dynamicColor: Flow<Boolean> = prefs.map { it[Keys.DYNAMIC] ?: false }.distinctUntilChanged()

    val testShuffle: Flow<Boolean> = prefs.map { it[Keys.SHUFFLE] ?: true }.distinctUntilChanged()

    val toolPrefs: Flow<ToolPrefs> = prefs.map { it.toToolPrefs() }.distinctUntilChanged()

    private fun Preferences.toToolPrefs(): ToolPrefs {
        val d = ToolPrefs()
        return ToolPrefs(
            penTool = this[Keys.PEN_TOOL]?.let { runCatching { PenTool.valueOf(it) }.getOrNull() } ?: d.penTool,
            penColor = this[Keys.PEN_COLOR] ?: d.penColor,
            penWidth = this[Keys.PEN_WIDTH] ?: d.penWidth,
            highlighterColor = this[Keys.HL_COLOR] ?: d.highlighterColor,
            highlighterWidth = this[Keys.HL_WIDTH] ?: d.highlighterWidth,
            shapeKind = this[Keys.SHAPE_KIND]?.let { runCatching { ShapeKind.valueOf(it) }.getOrNull() } ?: d.shapeKind,
            shapeStrokeColor = this[Keys.SHAPE_STROKE] ?: d.shapeStrokeColor,
            shapeStrokeWidth = this[Keys.SHAPE_WIDTH] ?: d.shapeStrokeWidth,
            shapeFillColor = this[Keys.SHAPE_FILL] ?: d.shapeFillColor,
            recentColors = this[Keys.RECENT]?.split(',')?.mapNotNull { it.toLongOrNull()?.toInt() } ?: emptyList(),
        )
    }

    suspend fun setThemeMode(m: ThemeMode) {
        store.edit { it[Keys.THEME] = m.name }
    }

    suspend fun setDynamicColor(on: Boolean) {
        store.edit { it[Keys.DYNAMIC] = on }
    }

    suspend fun setTestShuffle(on: Boolean) {
        store.edit { it[Keys.SHUFFLE] = on }
    }

    suspend fun updateToolPrefs(transform: (ToolPrefs) -> ToolPrefs) {
        store.edit { p ->
            val t = transform(p.toToolPrefs())
            p[Keys.PEN_TOOL] = t.penTool.name
            p[Keys.PEN_COLOR] = t.penColor
            p[Keys.PEN_WIDTH] = t.penWidth
            p[Keys.HL_COLOR] = t.highlighterColor
            p[Keys.HL_WIDTH] = t.highlighterWidth
            p[Keys.SHAPE_KIND] = t.shapeKind.name
            p[Keys.SHAPE_STROKE] = t.shapeStrokeColor
            p[Keys.SHAPE_WIDTH] = t.shapeStrokeWidth
            p[Keys.SHAPE_FILL] = t.shapeFillColor
            p[Keys.RECENT] = t.recentColors.joinToString(",") { (it.toLong() and 0xFFFFFFFFL).toString() }
        }
    }

    suspend fun addRecentColor(argb: Int) {
        updateToolPrefs { it.copy(recentColors = pushRecent(it.recentColors, argb)) }
    }
}
