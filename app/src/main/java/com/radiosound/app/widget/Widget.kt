package com.radiosound.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.Player
import com.radiosound.app.MainActivity
import com.radiosound.app.R
import com.radiosound.app.art.LogoLoader
import com.radiosound.app.data.FavoritesStore
import com.radiosound.app.data.Prefs
import com.radiosound.app.data.StationCatalog
import com.radiosound.app.playback.Items
import com.radiosound.app.playback.PlaybackService
import com.radiosound.app.ui.ThemeStore

/**
 * Pinta el widget del escritorio (3x1): logo a la izquierda; a su derecha nombre, lo que suena y los mandos.
 * Los botones mandan teclas multimedia al servicio de reproduccion (lo mismo que haria un auricular).
 */
object WidgetRenderer {
    @Volatile private var playing = false
    @Volatile private var stationId: String? = null
    @Volatile private var title = ""
    /** Lo que anuncia la emisora (artista - titulo), si lo emite. */
    @Volatile private var song = ""
    @Volatile private var restored = false

    /** El reproductor cambio (emisora, play/pausa...): actualiza el widget. */
    fun onPlayerChanged(context: Context, player: Player) {
        val app = context.applicationContext
        restored = true
        val item = player.currentMediaItem
        val id = Items.parseStation(item?.mediaId)?.first
        val station = StationCatalog.byId(app, id)
        playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        stationId = id
        title = station?.name ?: item?.mediaMetadata?.title?.toString().orEmpty()
        // Lo que anuncia la emisora (ICY): el servicio lo deja como artista del elemento que suena.
        song = item?.mediaMetadata?.artist?.toString().orEmpty()
        persist(app)
        render(app)
    }

    /** El servicio se paro: el widget vuelve a mostrar «play». */
    fun onServiceStopped(context: Context) {
        playing = false
        render(context.applicationContext)
    }

    fun render(context: Context) {
        val app = context.applicationContext
        restoreIfNeeded(app)
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, RadioWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = buildViews(app)
        for (id in ids) mgr.updateAppWidget(id, views)
    }

    private fun buildViews(ctx: Context): RemoteViews {
        val c = ThemeStore.now(ctx)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_radio)
        val station = StationCatalog.byId(ctx, stationId)

        // Fondo con el color de la combinacion y la transparencia elegida (0 % = opaco).
        val alpha = (255 * (100 - ThemeStore.widgetTransparency.value) / 100).coerceIn(0, 255)
        rv.setInt(R.id.widget_bg, "setColorFilter", c.surface.toArgb())
        rv.setInt(R.id.widget_bg, "setImageAlpha", alpha)

        rv.setTextViewText(R.id.widget_title, title.ifBlank { "RadioSound" })
        rv.setTextViewText(
            R.id.widget_sub,
            song.ifBlank { station?.subtitle ?: "Toca el logo" },
        )
        // Nombre y mandos, en el color de la combinacion elegida para la app; el resto, mas suave.
        rv.setTextColor(R.id.widget_title, c.ink.toArgb())
        rv.setTextColor(R.id.widget_sub, c.textMuted.toArgb())

        // El logo cuadrado: las esquinas las recorta el propio widget (clipToOutline + @drawable/widget_art_clip).
        val logo = station?.let { LogoLoader.load(ctx, it.id) }
        if (logo != null) rv.setImageViewBitmap(R.id.widget_logo, logo)
        else rv.setImageViewResource(R.id.widget_logo, R.drawable.ic_radio_placeholder)

        rv.setImageViewResource(R.id.btn_play, if (playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        // Corazon relleno si la emisora que suena es favorita, hueco si no.
        FavoritesStore.init(ctx)
        val isFav = stationId != null && stationId in FavoritesStore.keys.value
        rv.setImageViewResource(R.id.btn_fav, if (isFav) R.drawable.ic_w_heart_filled else R.drawable.ic_w_heart)
        rv.setOnClickPendingIntent(
            R.id.btn_fav,
            PendingIntent.getBroadcast(
                ctx, 77, Intent(ctx, FavoriteReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        for (id in intArrayOf(R.id.btn_prev, R.id.btn_play, R.id.btn_next, R.id.btn_fav)) {
            rv.setInt(id, "setColorFilter", c.ink.toArgb())
        }

        rv.setOnClickPendingIntent(R.id.btn_prev, mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        rv.setOnClickPendingIntent(R.id.btn_next, mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT))
        // Pulsar «play» cuando suena = pausa, y al reves.
        rv.setOnClickPendingIntent(
            R.id.btn_play,
            mediaKey(ctx, if (playing) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY),
        )

        // El logo (y los textos) abren la lista de emisoras.
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_LIST)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        rv.setOnClickPendingIntent(R.id.widget_logo, open)
        rv.setOnClickPendingIntent(R.id.widget_title, open)
        rv.setOnClickPendingIntent(R.id.widget_sub, open)
        return rv
    }

    /** Boton multimedia dirigido al servicio (se arranca en primer plano si hace falta). */
    private fun mediaKey(ctx: Context, keyCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(ctx, PlaybackService::class.java)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        return PendingIntent.getForegroundService(
            ctx, keyCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    // ---- Ultimo estado, para pintar el widget aunque el servicio no este en marcha --------

    private fun persist(ctx: Context) {
        Prefs.of(ctx).edit()
            .putString("widget_emisora", stationId.orEmpty())
            .putString("widget_titulo", title)
            .putString("widget_tema", song)
            .apply()
    }

    /** Id de la emisora que suena (o la ultima). Con el servicio parado se usa la ultima guardada. */
    fun currentStationId(ctx: Context): String? {
        restoreIfNeeded(ctx.applicationContext)
        return stationId
    }

    private fun restoreIfNeeded(ctx: Context) {
        if (restored) return
        synchronized(this) {
            if (restored) return
            val p = Prefs.of(ctx)
            stationId = p.getString("widget_emisora", "")?.takeIf { it.isNotBlank() }
            title = p.getString("widget_titulo", "").orEmpty()
            song = p.getString("widget_tema", "").orEmpty()
            restored = true
        }
    }
}

/** Pulsar el corazon del widget: marca/desmarca como favorita la emisora que suena (y repinta el widget). */
class FavoriteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = WidgetRenderer.currentStationId(context) ?: return
        FavoritesStore.toggle(context, id)
    }
}

class RadioWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetRenderer.render(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?,
    ) {
        WidgetRenderer.render(context)
    }
}
