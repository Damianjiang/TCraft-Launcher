package top.tcraft.launcher

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import kotlin.random.Random

object MusicPlayer {
    var playing by mutableStateOf(false)
        private set
    var trackName by mutableStateOf("")
        private set
    var available by mutableStateOf(0)
        private set
    var error by mutableStateOf("")
        private set

    private var context: Context? = null
    private var player: MediaPlayer? = null
    private var index = -1
    private var pausedForGame = false
    private var isPreparing = false
    private val failedTracks = HashSet<String>()

    fun dir(context: Context): File = File(context.filesDir, "TCL/Music")

    suspend fun downloadRemote(url: String, target: File, isCancelled: () -> Boolean = { false }) {
        target.parentFile?.mkdirs()
        Downloader.fetch(
            url = url,
            target = target,
            mirrors = emptyList(),
            isCancelled = isCancelled
        )
    }

    fun import(context: Context, uris: List<android.net.Uri>): Int {
        var count = 0
        uris.forEach { uri ->
            runCatching {
                val name = SafImporter.displayName(context, uri)
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in setOf("mp3", "wav", "ogg", "m4a", "flac", "aac")) return@runCatching
                dir(context).mkdirs()
                val target = File(dir(context), "music-${System.currentTimeMillis()}-$count.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: return@runCatching
                count++
            }
        }
        refresh(context)
        return count
    }

    fun tracks(context: Context): List<File> = dir(context).listFiles()
        ?.filter {
            it.isFile && it.extension.lowercase() in setOf("mp3", "wav", "ogg", "m4a", "flac", "aac")
        }
        ?.sortedBy { it.name.lowercase() }
        .orEmpty()

    fun init(context: Context) {
        this.context = context.applicationContext
        available = tracks(context.applicationContext).size
        if (LauncherPrefs.settingBool("MusicAutoPlay", false) && available > 0) {
            play(context.applicationContext)
        }
    }

    fun refresh(context: Context) {
        available = tracks(context).size
        failedTracks.clear()
        if (available == 0) stop()
    }

    fun volume(): Int = LauncherPrefs.settingInt("MusicVolume", 70).coerceIn(0, 100)

    fun setVolume(value: Int) {
        LauncherPrefs.setSetting("MusicVolume", value.coerceIn(0, 100))
        player?.setVolume(value / 100f, value / 100f)
    }

    fun playPause(context: Context): Boolean {
        if (playing) {
            pause()
            return true
        }
        return play(context)
    }

    fun play(context: Context): Boolean {
        val ctx = this.context ?: context.applicationContext.also { this.context = it }
        val list = tracks(ctx)
        available = list.size
        if (list.isEmpty()) return false
        if (isPreparing) return true
        failedTracks.clear()
        error = ""
        if (player != null && !playing) {
            return runCatching {
                player?.start()
                playing = true
                true
            }.getOrDefault(false)
        }
        val random = LauncherPrefs.settingBool("MusicRandom", false)
        val next = if (random) Random.nextInt(list.size) else (index + 1) % list.size
        return start(list, next)
    }

    private fun start(list: List<File>, target: Int): Boolean {
        releasePlayer()
        index = target.coerceIn(list.indices)
        val file = list[index]
        return runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setVolume(volume() / 100f, volume() / 100f)
            mp.setOnCompletionListener { nextInternal() }
            mp.setOnErrorListener { _, _, _ ->
                isPreparing = false
                playing = false
                failedTracks.add(file.absolutePath)
                error = "无法播放 ${file.name}"
                nextInternal()
                true
            }
            mp.setOnPreparedListener {
                // Ignore callbacks after release or replacement by a newer player.
                if (player !== mp) return@setOnPreparedListener
                isPreparing = false
                runCatching { it.start() }
                player = mp
                playing = true
                error = ""
                trackName = file.nameWithoutExtension
            }
            player = mp
            isPreparing = true
            mp.prepareAsync()
            true
        }.getOrElse {
            releasePlayer()
            isPreparing = false
            playing = false
            trackName = ""
            failedTracks.add(file.absolutePath)
            error = "无法播放 ${file.name}"
            false
        }
    }

    private fun nextInternal() {
        val ctx = context ?: return
        val list = tracks(ctx)
        if (list.isEmpty()) {
            stop()
            return
        }
        val playable = list.indices.filter { list[it].absolutePath !in failedTracks }
        if (playable.isEmpty()) {
            stop()
            return
        }
        val random = LauncherPrefs.settingBool("MusicRandom", false)
        val next = if (random) playable[Random.nextInt(playable.size)] else {
            playable.firstOrNull { it > index } ?: playable.first()
        }
        if (!start(list, next)) stop()
    }

    fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
        playing = false
    }

    fun resume() {
        if (player == null || isPreparing) return
        runCatching {
            player?.start()
            playing = true
        }
    }

    fun stop() {
        releasePlayer()
        playing = false
        trackName = ""
        index = -1
    }

    private fun releasePlayer() {
        isPreparing = false
        runCatching {
            player?.setOnPreparedListener(null)
            player?.setOnCompletionListener(null)
            player?.setOnErrorListener(null)
        }
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
    }

    fun onGameStarted() {
        if (!LauncherPrefs.settingBool("MusicPauseGame", true)) return
        if (playing) {
            pausedForGame = true
            pause()
        }
    }

    fun onGameEnded() {
        if (!pausedForGame) return
        pausedForGame = false
        if (LauncherPrefs.settingBool("MusicResumeGame", true)) resume()
    }
}
