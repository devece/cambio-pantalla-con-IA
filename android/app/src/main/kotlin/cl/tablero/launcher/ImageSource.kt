package cl.tablero.launcher

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Abre la foto que eligió el usuario. Los exploradores de archivos de las radios chinas entregan la foto de formas distintas:
 * algunos devuelven un content:// que no abre con openInputStream, otros un file:// o una ruta suelta. Se prueban varias
 * formas antes de rendirse; así una foto normal no falla solo por el explorador que se usó.
 *
 * Último recurso: si el proveedor de Descargas de la radio se niega a abrir el archivo, se averigua su ruta real
 * (columna _data, o el id "raw:/ruta" que usa Descargas) y se lee directo del almacenamiento.
 */
object ImageSource {
    fun open(context: Context, uri: Uri): InputStream? {
        val resolver = context.applicationContext.contentResolver
        runCatching { resolver.openInputStream(uri) }.getOrNull()?.let { return it }
        runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()?.let { return it }
        runCatching { resolver.openFileDescriptor(uri, "r")?.let { ParcelFileDescriptor.AutoCloseInputStream(it) } }.getOrNull()?.let { return it }
        val path = uri.path
        if (path != null && (uri.scheme == "file" || uri.scheme == null)) {
            openFile(path)?.let { return it }
        }
        // Descargas entrega ids "raw:/ruta" o un número: se prueban las direcciones equivalentes del proveedor de Descargas.
        val docId = runCatching { if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.getDocumentId(uri) else null }.getOrNull()
        if (docId != null) {
            if (docId.startsWith("raw:")) openFile(docId.removePrefix("raw:"))?.let { return it }
            docId.toLongOrNull()?.let { id ->
                for (base in listOf("content://downloads/public_downloads", "content://downloads/all_downloads", "content://downloads/my_downloads")) {
                    val alt = ContentUris.withAppendedId(Uri.parse(base), id)
                    runCatching { resolver.openInputStream(alt) }.getOrNull()?.let { return it }
                    realPath(context, alt)?.let { p -> openFile(p)?.let { return it } }
                }
            }
            // "primary:Download/Coche.jpg" y parecidos: almacenamiento interno.
            if (docId.startsWith("primary:")) {
                @Suppress("DEPRECATION")
                val root = Environment.getExternalStorageDirectory()
                openFile(File(root, docId.removePrefix("primary:")).path)?.let { return it }
            }
        }
        realPath(context, uri)?.let { p -> openFile(p)?.let { return it } }
        return null
    }

    /** La ruta real del archivo según el proveedor (columna _data), o null si no la entrega. */
    private fun realPath(context: Context, uri: Uri): String? = runCatching {
        context.applicationContext.contentResolver.query(uri, arrayOf("_data"), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
        }
    }.getOrNull()

    private fun openFile(path: String): InputStream? {
        val f = File(path)
        return if (f.isFile && f.canRead()) runCatching { FileInputStream(f) }.getOrNull() else null
    }
}
