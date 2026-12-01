package com.radiosound.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.radiosound.app.MainActivity
import com.radiosound.app.R
import com.radiosound.app.data.FavoritesStore
import com.radiosound.app.data.PlaybackStore
import com.radiosound.app.data.StationCatalog
import com.radiosound.app.eq.EqualizerController
import com.radiosound.app.ui.ThemeStore
import com.radiosound.app.widget.WidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * El reproductor. Un unico servicio con ExoPlayer y una sesion multimedia de biblioteca:
 * de ella beben la app, el widget, la notificacion, los auriculares, el Bluetooth del coche y Android Auto.
 *
 * La «lista de reproduccion» es la lista de emisoras que se veia al elegir una; siguiente / anterior
 * pasan de emisora en emisora (dando la vuelta al llegar al final).
 */
@UnstableApi
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer

    // Reintentos cuando una emisora se corta o no responde.
    private var failures = 0
    private var lastStationId: String? = null
    private var retryJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val app = applicationContext
        FavoritesStore.init(app)
        EqualizerController.init(app)
        ThemeStore.init(app)

        // Las emisoras usan http y https y a veces saltan de uno a otro al redirigir.
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(5_000)
            .setReadTimeoutMs(8_000)
        // ExoPlayer reintenta 6 veces seguidas una emision en directo antes de dar el fallo (unos 40 s con una direccion
        // caida): aqui solo 1 reintento (unos 11 s), y el servicio (handleError) prueba enseguida la siguiente direccion.
        val sources = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(DefaultDataSource.Factory(this, http))
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(1))
        // Empezar a sonar pronto: una radio en directo no necesita mucho colchon.
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 50_000, 1_500, 3_000)
            .build()

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sources)
            .setLoadControl(load)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar los auriculares
            .setWakeMode(C.WAKE_MODE_NETWORK) // con la pantalla apagada mantiene despierta la red
            .build()
        // Una radio no se acaba: siguiente en la ultima emisora vuelve a la primera.
        player.repeatMode = Player.REPEAT_MODE_ALL

        // Sesion de audio propia, para colgarle el ecualizador.
        val sessionId = getSystemService(AudioManager::class.java).generateAudioSessionId()
        player.audioSessionId = sessionId
        EqualizerController.attach(sessionId)

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, RadioPlayer(player), LibraryCallback())
            .setSessionActivity(openApp)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().also { it.setSmallIcon(R.drawable.ic_notification) },
        )

        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED,
                    )
                ) {
                    WidgetRenderer.onPlayerChanged(app, p)
                }
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) saveState()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Otra emisora (no el cambio de direccion de un reintento): se empieza de cero.
                val id = Items.parseStation(mediaItem?.mediaId)?.first
                if (id != lastStationId) {
                    lastStationId = id
                    failures = 0
                    retryJob?.cancel()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) failures = 0
            }

            /** Lo que anuncia la emisora (ICY: «artista - titulo») llega aqui, no en los metadatos del reproductor. */
            override fun onMetadata(metadata: Metadata) {
                for (i in 0 until metadata.length()) {
                    val entry = metadata.get(i)
                    if (entry is IcyInfo) showSong(entry.title)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // El usuario vuelve a darle a play tras un fallo: se empieza de cero.
                if (playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) failures = 0
            }

            override fun onPlayerError(error: PlaybackException) = handleError(error)
        })

        // Retoma la ultima lista (sin ponerla a sonar) para que el widget y la app muestren donde se quedo.
        scope.launch {
            val saved = savedQueue() ?: return@launch
            if (player.mediaItemCount == 0) player.setMediaItems(saved.first, saved.second, C.TIME_UNSET)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        saveState()
        retryJob?.cancel()
        WidgetRenderer.onServiceStopped(applicationContext)
        EqualizerController.detach()
        session?.release()
        session = null
        player.release()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * La emisora se corto o no responde: se reintenta con la misma direccion y luego con las otras. Pasados
     * los intentos se pone en pausa y el error queda a la vista (la app avisa; pulsar play vuelve a probar).
     */
    private fun handleError(error: PlaybackException) {
        val app = applicationContext
        val item = player.currentMediaItem ?: return
        val station = StationCatalog.byId(app, Items.parseStation(item.mediaId)?.first) ?: return
        failures++
        Log.w(TAG, "Fallo en ${station.name} (intento $failures): ${error.errorCodeName}")
        if (failures > station.streams.size * 4) {
            player.pause()
            return
        }
        // Primero se prueban las otras direcciones (si una esta caida, no se pierde tiempo repitiendola) y, al dar la
        // vuelta, se repite. Con una sola direccion se reintenta la misma.
        val streamIndex = failures % station.streams.size
        val index = player.currentMediaItemIndex
        retryJob?.cancel()
        retryJob = scope.launch {
            delay((1_500L * failures).coerceAtMost(6_000L))
            if (Items.parseStation(player.currentMediaItem?.mediaId)?.first != station.id) return@launch
            player.replaceMediaItem(index, Items.station(app, station, streamIndex))
            player.prepare()
            player.play()
        }
    }

    /**
     * Pone la cancion que anuncia la emisora como «artista» del elemento que suena: asi la ven la sesion (notificacion,
     * coche, Android Auto), la app y el widget. Solo cambian los metadatos (misma direccion): el sonido no se corta.
     * Un titulo vacio, o igual al nombre de la emisora, la quita.
     */
    private fun showSong(raw: String?) {
        val item = player.currentMediaItem ?: return
        val name = item.mediaMetadata.title?.toString()
        val song = raw?.trim()?.takeIf { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
        if (song == item.mediaMetadata.artist?.toString()) return
        Log.i(TAG, "suena en ${name}: ${song ?: "(nada anunciado)"}")
        player.replaceMediaItem(
            player.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setArtist(song).build()).build(),
        )
    }

    private fun saveState() {
        val n = player.mediaItemCount
        if (n == 0) return
        val ids = ArrayList<String>(n)
        for (i in 0 until n) Items.parseStation(player.getMediaItemAt(i).mediaId)?.first?.let { ids += it }
        if (ids.isEmpty()) return
        PlaybackStore.save(applicationContext, ids, Items.parseStation(player.currentMediaItem?.mediaId)?.first)
    }

    /** La ultima lista guardada (con su emisora actual) lista para el reproductor, o null si no hay. */
    private fun savedQueue(): Pair<List<MediaItem>, Int>? {
        val app = applicationContext
        val saved = PlaybackStore.load(app) ?: return null
        val all = StationCatalog.get(app)
        val stations = saved.ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
        if (stations.isEmpty()) return null
        val idx = stations.indexOfFirst { it.id == saved.currentId }.coerceAtLeast(0)
        return stations.map { Items.station(app, it) } to idx
    }

    /** Siguiente / anterior (de la app, del widget, de la notificacion, de los auriculares y del coche) pasan de emisora. */
    private class RadioPlayer(player: Player) : ForwardingPlayer(player) {
        override fun seekToNext() = seekToNextMediaItem()
        override fun seekToPrevious() = seekToPreviousMediaItem()
    }

    private companion object {
        const val TAG = "RadioSound"
        const val USER_AGENT = "RadioSound/0.1 (Android)"
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            Log.i(TAG, "onGetLibraryRoot de ${browser.packageName}")
            return scope.future { LibraryResult.ofItem(Items.root(), params) }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val all = Items.children(applicationContext, StationCatalog.get(applicationContext), parentId, FavoritesStore.keys.value)
            Log.i(TAG, "onGetChildren($parentId) de ${browser.packageName}: ${all?.size ?: "error"} elementos")
            if (all == null) {
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            } else {
                val from = (page.toLong() * pageSize).coerceAtMost(all.size.toLong()).toInt()
                val to = (from.toLong() + pageSize).coerceAtMost(all.size.toLong()).toInt()
                LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
            }
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val item = Items.item(applicationContext, StationCatalog.get(applicationContext), mediaId)
            if (item == null) LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE) else LibraryResult.ofItem(item, null)
        }

        /**
         * Aqui se convierte lo que piden los mandos (solo identificadores) en emisoras listas para sonar.
         * Una emisora del arbol del coche suena con su categoria entera como lista.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val app = applicationContext
            val all = StationCatalog.get(app)
            val first = Items.parseStation(mediaItems.firstOrNull()?.mediaId)
            player.shuffleModeEnabled = false
            player.repeatMode = Player.REPEAT_MODE_ALL
            if (mediaItems.size == 1 && first?.second != null) {
                val (id, category) = first
                val list = Items.stationsOfCategory(all, FavoritesStore.keys.value, category!!)
                val idx = list.indexOfFirst { it.id == id }
                if (idx >= 0) {
                    return@future MediaSession.MediaItemsWithStartPosition(list.map { Items.station(app, it) }, idx, C.TIME_UNSET)
                }
            }
            val resolved = mediaItems.mapNotNull { mi ->
                Items.parseStation(mi.mediaId)?.first?.let { id -> all.firstOrNull { it.id == id }?.let { Items.station(app, it) } }
            }
            // Una radio en directo siempre empieza por «ahora», no por una posicion.
            MediaSession.MediaItemsWithStartPosition(resolved, startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0)), C.TIME_UNSET)
        }

        /** Un boton de auriculares / coche con la app cerrada: retoma la ultima lista. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val saved = savedQueue()
            if (saved != null) {
                MediaSession.MediaItemsWithStartPosition(saved.first, saved.second, C.TIME_UNSET)
            } else {
                // Primera vez: la lista entera, empezando por la primera emisora.
                val app = applicationContext
                MediaSession.MediaItemsWithStartPosition(StationCatalog.get(app).map { Items.station(app, it) }, 0, C.TIME_UNSET)
            }
        }
    }
}
