package com.radiosound.app.art

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.radiosound.app.R
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.min

/** Los logos de las emisoras viajan dentro de la app (assets/logos/<id>.png, 256x256): nunca se rompen ni dependen de la red. */
object LogoLoader {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val missing = HashSet<String>()

    fun peek(id: String): Bitmap? = synchronized(this) { cache.get(id) }
    fun knownMissing(id: String): Boolean = synchronized(this) { id in missing }

    /** El logo de la emisora, o null si no hay imagen para ella. */
    fun load(context: Context, id: String): Bitmap? {
        peek(id)?.let { return it }
        if (knownMissing(id)) return null
        val bmp = try {
            context.applicationContext.assets.open("logos/$id.png").use { BitmapFactory.decodeStream(it) }
        } catch (_: Exception) {
            null
        }
        synchronized(this) { if (bmp != null) cache.put(id, bmp) else missing += id }
        return bmp
    }

    /** Esquinas redondeadas (para el widget, la notificacion y el coche). */
    fun rounded(src: Bitmap, radiusFraction: Float = 0.16f): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = min(src.width, src.height) * radiusFraction
        canvas.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), r, r, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    /** El dibujo de la app (una radio) para cuando no hay emisora elegida. */
    fun placeholder(context: Context, size: Int): Bitmap =
        ContextCompat.getDrawable(context, R.drawable.ic_radio_placeholder)!!.toBitmap(size, size)
}

/**
 * Sirve los logos por content:// (solo lectura). La notificacion, el Bluetooth del coche y Android Auto
 * no pueden leer los recursos de la app, pero si pedirnos esta imagen.
 * Direccion: content://<paquete>.logos/v<revision>/<id>.png
 */
class LogoProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "image/png"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException()
        if (mode != "r") throw FileNotFoundException("solo lectura")
        val name = uri.lastPathSegment ?: throw FileNotFoundException()
        val id = name.removeSuffix(".png")
        // Solo ids de letras, numeros y guiones: nada de rutas.
        if (id.isEmpty() || !id.all { it.isLetterOrDigit() || it == '-' }) throw FileNotFoundException()
        val dir = File(ctx.cacheDir, "logos_$REV").apply { mkdirs() }
        val file = File(dir, "$id.png")
        if (!file.exists() || file.length() == 0L) {
            val tmp = File(dir, "$id.png.tmp")
            try {
                ctx.assets.open("logos/$id.png").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } catch (_: Exception) {
                // Sin logo: se sirve el dibujo de la app.
                tmp.outputStream().use { LogoLoader.placeholder(ctx, 256).compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            tmp.renameTo(file)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        /** Subelo si cambian los logos, para que Android Auto y el coche no reutilicen imagenes viejas. */
        private const val REV = 1

        fun uriFor(context: Context, stationId: String): Uri =
            Uri.parse("content://${context.packageName}.logos/v$REV/$stationId.png")
    }
}
