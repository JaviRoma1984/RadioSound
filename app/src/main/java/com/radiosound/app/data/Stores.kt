package com.radiosound.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Unico fichero de preferencias de la app. */
object Prefs {
    fun of(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("radiosound", Context.MODE_PRIVATE)
}

/** Emisoras favoritas (el corazon). Se guardan por su id. */
object FavoritesStore {
    private const val KEY = "favoritas"
    private val _keys = MutableStateFlow<Set<String>>(emptySet())
    val keys: StateFlow<Set<String>> = _keys

    @Volatile
    private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _keys.value = Prefs.of(context).getStringSet(KEY, emptySet())!!.toSet()
            loaded = true
        }
    }

    fun toggle(context: Context, stationId: String) {
        init(context)
        val next = _keys.value.toMutableSet()
        if (!next.add(stationId)) next.remove(stationId)
        _keys.value = next
        // Hay que guardar una copia: SharedPreferences no admite que se modifique el conjunto entregado.
        Prefs.of(context).edit().putStringSet(KEY, HashSet(next)).apply()
        // El corazon del widget cambia de hueco a relleno (y al reves).
        com.radiosound.app.widget.WidgetRenderer.render(context)
    }
}

/** Ultima lista de emisoras y la que sonaba: para retomarla al abrir la app, desde el widget o con los auriculares. */
object PlaybackStore {
    class Saved(val ids: List<String>, val currentId: String?)

    fun save(context: Context, ids: List<String>, currentId: String?) {
        Prefs.of(context).edit()
            .putString("cola_ids", ids.joinToString(","))
            .putString("cola_actual", currentId ?: "")
            .apply()
    }

    fun load(context: Context): Saved? {
        val p = Prefs.of(context)
        val raw = p.getString("cola_ids", null) ?: return null
        val ids = raw.split(',').filter { it.isNotBlank() }
        if (ids.isEmpty()) return null
        return Saved(ids, p.getString("cola_actual", "")?.takeIf { it.isNotBlank() })
    }
}
