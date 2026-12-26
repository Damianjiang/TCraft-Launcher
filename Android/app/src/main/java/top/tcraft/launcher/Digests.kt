package top.tcraft.launcher

import java.io.File
import java.security.MessageDigest
import top.tcraft.launcher.model.Instance

// Single digest primitive for file/string hashing across the launcher.
object Digests {
    private const val BUFFER = 64 * 1024
    private const val HEX = "0123456789abcdef"

    private fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val value = b.toInt() and 0xff
            append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
    }

    fun of(text: String, algorithm: String = "SHA-1"): String =
        hex(MessageDigest.getInstance(algorithm).digest(text.toByteArray(Charsets.UTF_8)))

    fun of(file: File, algorithm: String = "SHA-256", prefix: String? = null): String {
        val digest = MessageDigest.getInstance(algorithm)
        if (prefix != null) digest.update(prefix.toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return hex(digest.digest())
    }

    fun sha1(file: File): String = of(file, "SHA-1")
    fun sha256(file: File): String = of(file, "SHA-256")

    // Git blob hash used by JRE runtime manifests: "blob <size>\0" header + content.
    fun gitBlobSha1(file: File): String = of(file, "SHA-1", "blob ${file.length()}\u0000")

    fun stableId(instance: Instance): String = of("${instance.gameDir}|${instance.version}")
}
