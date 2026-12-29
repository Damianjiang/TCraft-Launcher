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
        if (autoPlayEnabled() && available > 0) {
            play(context.applicationContext)
        }
    }

    fun refresh(context: Context) {
        available = tracks(context).size
        failedTracks.clear()
        if (available == 0) stop()
    }

    private fun autoPlayEnabled(): Boolean =
        LauncherPrefs.settingBool("UiMusicAuto", LauncherPrefs.settingBool("MusicAutoPlay", false))

    private fun randomEnabled(): Boolean =
        LauncherPrefs.settingBool("UiMusicRandom", LauncherPrefs.settingBool("MusicRandom", false))

    private fun gameStopMode(): Boolean =
        LauncherPrefs.settingBool("UiMusicStop", LauncherPrefs.settingBool("MusicPauseGame", true))

    private fun gameStartMode(): Boolean = LauncherPrefs.settingBool("UiMusicStart", false)

    fun volume(): Int {
        val legacy = LauncherPrefs.settingInt("UiMusicVolume", -1)
        if (legacy >= 0) return (legacy / 10).coerceIn(0, 100)
        return LauncherPrefs.settingInt("UiVolume", LauncherPrefs.settingInt("MusicVolume", 60)).coerceIn(0, 100)
    }

    fun setVolume(value: Int) {
        val v = value.coerceIn(0, 100)
        LauncherPrefs.setSetting("UiVolume", v)
        LauncherPrefs.setSetting("UiMusicVolume", v * 10)
        LauncherPrefs.setSetting("MusicVolume", v)
        player?.setVolume(v / 100f, v / 100f)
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
        val random = randomEnabled()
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
                // Ignore callbacks from released or replaced players.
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
        val random = randomEnabled()
        val next = if (random && playable.size > 1) {
            playable[(playable.indexOf(index).let { if (it < 0) 0 else it } + 1 + Random.nextInt(playable.size - 1)) % playable.size]
        } else if (random) {
            playable[0]
        } else {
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
        if (gameStopMode()) pauseForGame() else if (gameStartMode()) resumeAfterGame()
    }

    fun onGameEnded() {
        if (gameStopMode()) resumeAfterGame() else if (gameStartMode()) pauseForGame()
    }

    private fun pauseForGame() {
        pausedForGame = true
        pause()
    }

    private fun resumeAfterGame() {
        if (player == null || isPreparing) return
        resume()
    }
}
