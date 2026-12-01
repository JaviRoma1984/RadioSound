package com.radiosound.app.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.radiosound.app.data.StationCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lo que la pantalla necesita saber del reproductor. */
data class PlayerUi(
    val connected: Boolean = false,
    val hasMedia: Boolean = false,
    /** Id de la emisora que suena (o que sonaba la ultima). */
    val stationId: String? = null,
    val name: String = "",
    /** Lo que anuncia la emisora (artista - titulo), si lo emite. */
    val song: String = "",
    /** true si debe verse el boton de pausa (suena, esta conectando o reintentando). */
    val showPause: Boolean = false,
    val state: Int = Player.STATE_IDLE,
    /** La emisora no responde (y se ha dejado de reintentar). */
    val error: Boolean = false,
    val index: Int = 0,
    val count: Int = 0,
) {
    /** Conectando o reintentando: pulsado play pero aun no suena. */
    val connecting: Boolean get() = showPause && state != Player.STATE_READY
}

/** La app como mando del servicio: un MediaController compartido por todas las pantallas. */
object PlayerConnection {
    private var future: ListenableFuture<MediaController>? = null
    @Volatile
    private var controller: MediaController? = null
    private lateinit var app: Context
    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    fun connect(context: Context) {
        if (future != null) return
        app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    // El servicio se paro (o el sistema lo mato): se vuelve a conectar al siguiente uso.
                    this@PlayerConnection.controller = null
                    future = null
                    _ui.value = PlayerUi()
                }
            })
            .buildAsync()
        future = f
        f.addListener(
            {
                try {
                    val c = f.get()
                    controller = c
                    c.addListener(listener)
                    refresh()
                } catch (_: Exception) {
                    future = null
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    private fun refresh() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val id = Items.parseStation(item?.mediaId)?.first
        val station = StationCatalog.byId(app, id)
        val name = station?.name ?: item?.mediaMetadata?.title?.toString().orEmpty()
        // La sesion manda la emisora como titulo y la «cancion» como artista; por si no fuera asi, se admite tambien al reves.
        val md = c.mediaMetadata
        val title = md.title?.toString().orEmpty()
        val artist = md.artist?.toString().orEmpty()
        val song = listOf(artist, title).firstOrNull { it.isNotBlank() && !it.equals(name, ignoreCase = true) }.orEmpty()
        val state = c.playbackState
        _ui.value = PlayerUi(
            connected = true,
            hasMedia = item != null,
            stationId = id,
            name = name,
            song = song,
            showPause = c.playWhenReady && state != Player.STATE_ENDED,
            state = state,
            error = c.playerError != null && !c.playWhenReady,
            index = c.currentMediaItemIndex,
            count = c.mediaItemCount,
        )
    }

    // ---- Elegir que suena ---------------------------------------------------------------

    /**
     * Sintoniza una emisora. [queue] es la lista que se veia (siguiente / anterior pasan por ella). Si esa lista ya
     * es la que suena, solo se cambia de emisora dentro de ella.
     */
    fun playStation(id: String, queue: List<String>) {
        val c = controller ?: return
        val ids = queue.ifEmpty { listOf(id) }
        val index = ids.indexOf(id).coerceAtLeast(0)
        val current = (0 until c.mediaItemCount).map { Items.parseStation(c.getMediaItemAt(it).mediaId)?.first }
        if (current == ids) {
            if (c.currentMediaItemIndex != index) c.seekToDefaultPosition(index)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
        } else {
            c.setMediaItems(ids.map { MediaItem.Builder().setMediaId(Items.stationId(it)).build() }, index, C.TIME_UNSET)
            c.prepare()
        }
        c.play()
    }

    // ---- Mandos -------------------------------------------------------------------------

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playWhenReady && c.playbackState != Player.STATE_ENDED && c.playerError == null) {
            c.pause()
        } else {
            // Parada, en pausa o con error: se vuelve a sintonizar «en directo».
            if (c.playbackState == Player.STATE_IDLE || c.playerError != null) c.prepare()
            else if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }
}
