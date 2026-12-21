package top.tcraft.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import top.tcraft.launcher.model.Instance
import java.io.File
import java.io.FileOutputStream

object InstanceIcon {
    private const val NAME = "custom-icon.png"
    private const val MAX_PX = 256

    fun file(instance: Instance): File? =
        runCatching { File(InstancePaths.dataDir(instance), NAME) }.getOrNull()
            ?.takeIf { it.isFile }

    fun has(instance: Instance): Boolean = file(instance) != null

    fun save(context: Context, instance: Instance, uri: Uri): Boolean {
        return runCatching {
            val target = File(InstancePaths.dataDir(instance), NAME)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return false
            val sample = sampleSize(bounds.outWidth, bounds.outHeight, MAX_PX)
            val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            }
            if (bitmap == null) return false
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            target.isFile
        }.getOrDefault(false)
    }

    fun clear(instance: Instance) {
        runCatching { file(instance)?.delete() }
    }

    fun bitmap(instance: Instance): Bitmap? {
        val file = file(instance) ?: return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0) return null
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_PX) }
            )
        }.getOrNull()
    }

    private fun sampleSize(w: Int, h: Int, targetPx: Int): Int {
        var sample = 1
        var longSide = maxOf(w, h)
        while (longSide / sample > targetPx) sample *= 2
        return sample
    }
}
