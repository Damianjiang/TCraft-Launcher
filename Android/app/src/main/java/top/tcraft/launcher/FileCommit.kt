package top.tcraft.launcher

import java.io.File

// Commit a temporary/part file as the final target: rename, else copy and remove.
// Single implementation for downloads, config writes and exports.
fun File.commitTo(target: File) {
    if (target.exists()) target.delete()
    if (!renameTo(target)) {
        copyTo(target, overwrite = true)
        delete()
    }
}
