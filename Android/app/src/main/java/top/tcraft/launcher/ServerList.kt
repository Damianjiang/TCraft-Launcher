package top.tcraft.launcher

import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.GZIPInputStream

object ServerList {
    data class Entry(val name: String, val ip: String)

    fun read(instance: top.tcraft.launcher.model.Instance): List<Entry> {
        val file = File(InstancePaths.dataDir(instance), "servers.dat")
        if (!file.isFile) return emptyList()
        return runCatching {
            DataInputStream(GZIPInputStream(BufferedInputStream(FileInputStream(file)))).use { input ->
                val rootType = input.readUnsignedByte()
                if (rootType != 10) return emptyList()
                input.readUTF()
                val root = readCompound(input)
                val servers = root["servers"] as? List<*> ?: return emptyList()
                servers.mapNotNull { raw ->
                    val map = raw as? Map<*, *> ?: return@mapNotNull null
                    val name = map["name"]?.toString().orEmpty()
                    val ip = map["ip"]?.toString().orEmpty()
                    if (ip.isBlank()) null else Entry(name.ifBlank { ip }, ip)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun readCompound(input: DataInputStream): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        while (true) {
            val type = input.readUnsignedByte()
            if (type == 0) break
            val name = input.readUTF()
            map[name] = readPayload(input, type)
        }
        return map
    }

    private fun readPayload(input: DataInputStream, type: Int): Any? = when (type) {
        1 -> input.readByte()
        2 -> input.readShort()
        3 -> input.readInt()
        4 -> input.readLong()
        5 -> input.readFloat()
        6 -> input.readDouble()
        7 -> ByteArray(input.readInt().coerceAtLeast(0)).also { input.readFully(it) }
        8 -> input.readUTF()
        9 -> {
            val elementType = input.readUnsignedByte()
            val size = input.readInt().coerceAtLeast(0)
            ArrayList<Any?>(size).apply {
                repeat(size) { add(readPayload(input, elementType)) }
            }
        }
        10 -> readCompound(input)
        11 -> IntArray(input.readInt().coerceAtLeast(0)) { input.readInt() }
        12 -> LongArray(input.readInt().coerceAtLeast(0)) { input.readLong() }
        else -> null
    }
}
