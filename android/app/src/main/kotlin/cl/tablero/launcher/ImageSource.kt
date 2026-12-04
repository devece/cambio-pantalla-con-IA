package cl.tablero.launcher

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Abre la foto que eligió el usuario. Los exploradores de archivos de las radios chinas entregan la foto de formas distintas:
 * algunos devuelven un content:// que no abre con openInputStream, otros un file:// o una ruta suelta. Se prueban varias
 * formas antes de rendirse; así una foto normal no falla solo por el explorador que se usó.
 */
object ImageSource {
    fun open(context: Context, uri: Uri): InputStream? {
        val resolver = context.applicationContext.contentResolver
        runCatching { resolver.openInputStream(uri) }.getOrNull()?.let { return it }
        runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }.getOrNull()?.let { return it }
        runCatching { resolver.openFileDescriptor(uri, "r")?.let { ParcelFileDescriptor.AutoCloseInputStream(it) } }.getOrNull()?.let { return it }
        val path = uri.path
        if (path != null && (uri.scheme == "file" || uri.scheme == null)) {
            val f = File(path)
            if (f.isFile && f.canRead()) return runCatching { FileInputStream(f) }.getOrNull()
        }
        return null
    }
}
