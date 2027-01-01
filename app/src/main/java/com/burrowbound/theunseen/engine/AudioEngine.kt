package com.burrowbound.theunseen.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.*
import kotlin.random.Random

/**
 * Real-time procedural Alien Ambience, Dynamic Tension/Pursuit Soundtrack,
 * and Cavern-Echoed SFX Synthesizer using Android AudioTrack (stereo 16-bit PCM).
 *
 * Generates an infinite, non-repeating subterranean alien soundscape:
 * - Deep detuned abyssal drone + cavern air rumble
 * - Eerie drifting alien glass/choir harmonic pads (Em9 / dark Lydian)
 * - Occasional distant pitch-gliding alien bio-resonance calls
 * - Dynamic tension heartbeat & dissonant bowed-metal swells
 * - Urgent pursuit sub-bass pulse
 * - Stereo cavern ping-pong echo delay
 * - Procedural foley & horror SFX for every in-game event
 */
class AudioEngine(private val context: Context) {
    @Volatile var masterVolume: Float = 0.92f
    @Volatile var ambientVolume: Float = 0.85f
    @Volatile var sfxVolume: Float = 0.96f

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private val gameMusicAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    @Volatile private var targetTension: Float = 0f
    @Volatile private var targetPursuit: Float = 0f
    @Volatile private var targetProximity: Float = 0f
    @Volatile private var targetOutdoorMix: Float = 0f
    @Volatile private var silenceTimer: Float = 0f
    @Volatile private var running: Boolean = false
    @Volatile private var paused: Boolean = false

    private var audioThread: Thread? = null
    private var track: AudioTrack? = null
    @Volatile private var musicPlayer: MediaPlayer? = null
    private var playlist: MutableList<String> = mutableListOf()
    private var playlistIndex: Int = 0
    private val rng = Random(1051)

    private fun safeUnit(v: Float, fallback: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else fallback

    // Real CC0 recorded canine vocalizations loaded into low-latency SoundPool!
    private var soundPool: SoundPool? = null
    private val dogBarkIds = mutableListOf<Int>()
    private val dogClipDurations = mutableMapOf<Int, Float>()
    private var dogFrenzyId = 0
    private var dogSnarlId = 0
    private var dogGrowlId = 0
    @Volatile private var dogSfxLoaded = false
    @Volatile private var pausedAtNs = 0L
    @Volatile private var lastAppliedMusicVol = -1f

    private class ActiveDogStream(
        val streamId: Int,
        val ownerId: String,
        val effectiveScale: Float,
        var expireAtNs: Long,
        var lastLeft: Float,
        var lastRight: Float
    )

    private val activeDogStreams = mutableListOf<ActiveDogStream>()

    private enum class SfxType {
        DRIP_ECHO, ALARM_DISTANT, SWITCH_THROW, DOOR_HYDRAULIC,
        ALERT_STING, CAPTURE_DEATH, CRATE_SCRAPE,
        ALIEN_LAND, ALIEN_CRAWL, ALIEN_STEP, SOLDIER_RADIO, SOLDIER_BOOT,
        CAMO_ON, GUNSHOT, DOOR_SLAM, FENCE_RATTLE, ELECTRIC_ARC,
        LINK_ENTER, LINK_EXIT, LURE_PING, OVERHEAT_WARN, EXPLOSION,
        WARP_ZIP, UNLOCK_CHIME, ROBOT_STEP,
        ROBOT_CHATTER_IDLE, ROBOT_CHATTER_ACK, ROBOT_CHATTER_QUERY
    }

    init {
        initSoundPool()
    }

    private fun initSoundPool() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()
            sp.setOnLoadCompleteListener { _, _, status ->
                if (status == 0) dogSfxLoaded = true
            }
            val barkDurations = floatArrayOf(0.365f, 0.363f, 0.390f, 0.480f, 0.480f, 0.670f, 0.390f)
            for (i in 1..7) {
                try {
                    val afd = context.assets.openFd("sfx/dog_bark_$i.wav")
                    val id = sp.load(afd, 1)
                    dogBarkIds += id
                    dogClipDurations[id] = barkDurations[i - 1]
                    afd.close()
                } catch (_: Exception) {}
            }
            try {
                val afd = context.assets.openFd("sfx/dog_frenzy.wav")
                dogFrenzyId = sp.load(afd, 1)
                dogClipDurations[dogFrenzyId] = 2.039f
                afd.close()
            } catch (_: Exception) {}
            try {
                val afd = context.assets.openFd("sfx/dog_snarl.mp3")
                dogSnarlId = sp.load(afd, 1)
                dogClipDurations[dogSnarlId] = 1.907f
                afd.close()
            } catch (_: Exception) {}
            try {
                val afd = context.assets.openFd("sfx/dog_growl.ogg")
                dogGrowlId = sp.load(afd, 1)
                dogClipDurations[dogGrowlId] = 0.608f
                afd.close()
            } catch (_: Exception) {}
            soundPool = sp
        } catch (_: Exception) {}
    }

    private fun playTrackedDogClip(
        soundId: Int,
        gain: Float,
        pan: Float,
        priority: Int,
        rate: Float,
        clipBaseScale: Float,
        volumeScale: Float,
        ownerId: String?
    ) {
        if (paused || !dogSfxLoaded || soundId == 0) return
        val sp = soundPool ?: return
        val effectiveScale = clipBaseScale * volumeScale
        val vol = (gain * effectiveScale * safeUnit(sfxVolume, 0.96f) * safeUnit(masterVolume, 0.92f)).coerceIn(0f, 1.0f)
        if (vol <= 0.001f) return
        val clampedPan = pan.coerceIn(-1f, 1f)
        val left = (vol * (1f - clampedPan.coerceAtLeast(0f) * 0.55f)).coerceIn(0f, 1f)
        val right = (vol * (1f + clampedPan.coerceAtMost(0f) * 0.55f)).coerceIn(0f, 1f)
        try {
            val nowNs = System.nanoTime()
            // Prevent a single dog from stacking overlapping clips and saturating AudioFlinger / SoundPool!
            if (ownerId != null) {
                synchronized(activeDogStreams) {
                    activeDogStreams.removeAll { nowNs >= it.expireAtNs }
                    val mine = activeDogStreams.filter { it.ownerId == ownerId }
                    if (mine.size >= 2) {
                        val oldest = mine.minByOrNull { it.expireAtNs }
                        if (oldest != null) {
                            try { sp.stop(oldest.streamId) } catch (_: Exception) {}
                            activeDogStreams.remove(oldest)
                        }
                    }
                }
            }
            val streamId = sp.play(soundId, left, right, priority, 0, rate)
            if (streamId != 0 && ownerId != null) {
                val durSec = ((dogClipDurations[soundId] ?: 0.5f) / rate) - 0.02f
                if (durSec > 0.05f) {
                    val expireAtNs = nowNs + (durSec * 1_000_000_000f).toLong()
                    synchronized(activeDogStreams) {
                        activeDogStreams.removeAll { it.streamId == streamId || nowNs >= it.expireAtNs }
                        activeDogStreams += ActiveDogStream(streamId, ownerId, effectiveScale, expireAtNs, left, right)
                    }
                }
            }
        } catch (_: Exception) {}
    }

    fun playDogBark(
        gain: Float = 1f,
        pan: Float = 0f,
        fierce: Boolean = false,
        ownerId: String? = null,
        volumeScale: Float = 1f,
        allowFrenzy: Boolean = true
    ) {
        if (dogBarkIds.isEmpty()) return
        val useFrenzy = allowFrenzy && fierce && dogFrenzyId != 0 && rng.nextFloat() < 0.16f
        val id = if (useFrenzy) dogFrenzyId else dogBarkIds[rng.nextInt(dogBarkIds.size)]
        val rate = if (fierce) 0.90f + rng.nextFloat() * 0.22f else 0.86f + rng.nextFloat() * 0.18f
        playTrackedDogClip(id, gain, pan, priority = 2, rate = rate, clipBaseScale = 0.56f, volumeScale = volumeScale, ownerId = ownerId)
    }

    fun playDogSnarl(
        gain: Float = 0.8f,
        pan: Float = 0f,
        ownerId: String? = null,
        volumeScale: Float = 1f
    ) {
        val rate = 0.92f + rng.nextFloat() * 0.14f
        playTrackedDogClip(dogSnarlId, gain, pan, priority = 2, rate = rate, clipBaseScale = 0.24f, volumeScale = volumeScale, ownerId = ownerId)
    }

    fun playDogGrowl(
        gain: Float = 0.75f,
        pan: Float = 0f,
        ownerId: String? = null,
        volumeScale: Float = 1f
    ) {
        val rate = 0.86f + rng.nextFloat() * 0.18f
        playTrackedDogClip(dogGrowlId, gain, pan, priority = 1, rate = rate, clipBaseScale = 0.26f, volumeScale = volumeScale, ownerId = ownerId)
    }

    fun updateDogSpatial(ownerId: String, gain: Float, pan: Float) {
        if (paused) return
        val sp = soundPool ?: return
        val nowNs = System.nanoTime()
        val clampedPan = pan.coerceIn(-1f, 1f)
        val leftFactor = 1f - clampedPan.coerceAtLeast(0f) * 0.55f
        val rightFactor = 1f + clampedPan.coerceAtMost(0f) * 0.55f
        val sfxMaster = safeUnit(sfxVolume, 0.96f) * safeUnit(masterVolume, 0.92f)
        synchronized(activeDogStreams) {
            if (activeDogStreams.isEmpty()) return
            val it = activeDogStreams.iterator()
            while (it.hasNext()) {
                val s = it.next()
                if (nowNs >= s.expireAtNs) {
                    it.remove()
                    continue
                }
                if (s.ownerId != ownerId) continue
                val vol = (gain * s.effectiveScale * sfxMaster).coerceIn(0f, 1f)
                if (vol <= 0.001f) {
                    try { sp.stop(s.streamId) } catch (_: Exception) {}
                    it.remove()
                    continue
                }
                val left = (vol * leftFactor).coerceIn(0f, 1f)
                val right = (vol * rightFactor).coerceIn(0f, 1f)
                if (abs(left - s.lastLeft) >= 0.005f || abs(right - s.lastRight) >= 0.005f) {
                    try { sp.setVolume(s.streamId, left, right) } catch (_: Exception) {}
                    s.lastLeft = left
                    s.lastRight = right
                }
            }
        }
    }

    fun stopDogSounds() {
        val sp = soundPool ?: return
        synchronized(activeDogStreams) {
            for (s in activeDogStreams) {
                try { sp.stop(s.streamId) } catch (_: Exception) {}
            }
            activeDogStreams.clear()
        }
    }

    private data class SfxRequest(
        val type: SfxType,
        val gain: Float,
        val pan: Float,
        val rate: Float
    )

    private class ActiveVoice(
        var active: Boolean = false,
        var type: SfxType = SfxType.DRIP_ECHO,
        var gain: Float = 1f,
        var panL: Float = 0.7f,
        var panR: Float = 0.7f,
        var rate: Float = 1f,
        var age: Float = 0f,
        var duration: Float = 0.5f,
        var phase: Float = 0f,
        var phase2: Float = 0f,
        var lpState: Float = 0f
    )

    private val sfxQueue = ConcurrentLinkedQueue<SfxRequest>()

    fun applyMusicVolume() {
        try {
            val mp = musicPlayer ?: return
            val duck = if (silenceTimer > 0f) 0.12f else 1f
            val m = safeUnit(masterVolume, 0.92f)
            val a = safeUnit(ambientVolume, 0.85f)
            val v = (m * a * duck).coerceIn(0f, 1f)
            if (abs(v - lastAppliedMusicVol) >= 0.004f) {
                mp.setVolume(v, v)
                lastAppliedMusicVol = v
            }
        } catch (_: Exception) {
            lastAppliedMusicVol = -1f
        }
    }

    private fun requestGameAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(gameMusicAttrs)
                    .setWillPauseWhenDucked(false)
                    .build().also { focusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        } catch (e: Exception) {
            Log.w("TheUnseenAudio", "AudioFocus request failed: ${e.message}")
        }
    }

    @Synchronized
    private fun playNextTrack() {
        try {
            if (playlist.isEmpty()) {
                val files = context.assets.list("audio")
                    ?.filter { it.endsWith(".mp3", ignoreCase = true) }
                    ?.shuffled()
                    ?: emptyList()
                playlist.addAll(files)
                playlistIndex = 0
            }
            if (playlist.isEmpty()) {
                Log.w("TheUnseenAudio", "No MP3 tracks found in assets/audio")
                return
            }
            val trackName = playlist[playlistIndex % playlist.size]
            playlistIndex = (playlistIndex + 1) % playlist.size

            val old = musicPlayer
            musicPlayer = null
            lastAppliedMusicVol = -1f
            try { old?.release() } catch (_: Exception) {}

            val afd = context.assets.openFd("audio/$trackName")
            val newPlayer = MediaPlayer().apply {
                setAudioAttributes(gameMusicAttrs)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = false
                setOnCompletionListener {
                    if (running && !paused) playNextTrack()
                }
                setOnErrorListener { _, what, extra ->
                    Log.w("TheUnseenAudio", "MediaPlayer error what=$what extra=$extra on $trackName")
                    if (running && !paused) playNextTrack()
                    true
                }
                prepare()
            }
            val duck = if (silenceTimer > 0f) 0.12f else 1f
            val m = safeUnit(masterVolume, 0.92f)
            val a = safeUnit(ambientVolume, 0.85f)
            val s = safeUnit(sfxVolume, 0.96f)
            val v = (m * a * duck).coerceIn(0f, 1f)
            newPlayer.setVolume(v, v)
            musicPlayer = newPlayer
            lastAppliedMusicVol = v
            if (running && !paused) {
                newPlayer.start()
            }
            if (v <= 0.001f) {
                Log.w("TheUnseenAudio", "Music track muted by app volume settings: $trackName (master=$m, ambient=$a, sfx=$s)")
            } else {
                Log.i("TheUnseenAudio", "Playing track: $trackName (vol=${"%.2f".format(v)}, master=${"%.2f".format(m)}, ambient=${"%.2f".format(a)}, sfx=${"%.2f".format(s)})")
            }
        } catch (e: Exception) {
            Log.e("TheUnseenAudio", "playNextTrack failed: ${e.message}", e)
            musicPlayer = null
        }
    }

    @Synchronized
    fun startStems() {
        val wasPaused = paused
        paused = false
        if (wasPaused && pausedAtNs != 0L) {
            val deltaNs = System.nanoTime() - pausedAtNs
            pausedAtNs = 0L
            synchronized(activeDogStreams) {
                for (s in activeDogStreams) s.expireAtNs += deltaNs
            }
        }
        requestGameAudioFocus()
        try { soundPool?.autoResume() } catch (_: Exception) {}
        val startingFresh = !running
        running = true
        try {
            val mp = musicPlayer
            if (mp == null) {
                playNextTrack()
            } else if (!mp.isPlaying) {
                lastAppliedMusicVol = -1f
                applyMusicVolume()
                mp.start()
            } else {
                lastAppliedMusicVol = -1f
                applyMusicVolume()
            }
        } catch (e: Exception) {
            Log.w("TheUnseenAudio", "Restarting music track after error: ${e.message}")
            playNextTrack()
        }
        if (!startingFresh) {
            try { track?.play() } catch (_: Exception) {}
            return
        }
        Log.i("TheUnseenAudio", "AudioEngine started (master=${"%.2f".format(safeUnit(masterVolume, 0.92f))}, ambient=${"%.2f".format(safeUnit(ambientVolume, 0.85f))}, sfx=${"%.2f".format(safeUnit(sfxVolume, 0.96f))})")
        audioThread = Thread({ runAudioLoop() }, "BurrowboundAlienAudio").apply {
            priority = Thread.MAX_PRIORITY
            isDaemon = true
            start()
        }
    }

    fun updateDynamicMix(dt: Float, tension: Float, pursuit: Float, proximity: Float = 0f, outdoorMix: Float = 0f) {
        targetTension = tension.coerceIn(0f, 1f)
        targetPursuit = pursuit.coerceIn(0f, 1f)
        targetProximity = proximity.coerceIn(0f, 1f)
        targetOutdoorMix = outdoorMix.coerceIn(0f, 1f)
        if (silenceTimer > 0f) {
            silenceTimer = max(0f, silenceTimer - dt)
        }
        applyMusicVolume()
    }

    fun triggerDramaticSilence(durationSec: Float = 0.85f) {
        silenceTimer = max(silenceTimer, durationSec)
    }

    @Synchronized
    fun pauseAll() {
        if (!paused) {
            pausedAtNs = System.nanoTime()
        }
        paused = true
        lastAppliedMusicVol = -1f
        try { soundPool?.autoPause() } catch (_: Exception) {}
        try { track?.pause() } catch (_: Exception) {}
        try { musicPlayer?.pause() } catch (_: Exception) {}
    }

    fun playSfx(name: String, gain: Float = 1f, pan: Float = 0f, rate: Float = 1f) {
        if (!running || paused) return
        val type = when (name) {
            "drip_echo" -> SfxType.DRIP_ECHO
            "alarm_distant" -> SfxType.ALARM_DISTANT
            "switch_throw" -> SfxType.SWITCH_THROW
            "door_hydraulic" -> SfxType.DOOR_HYDRAULIC
            "alert_sting" -> SfxType.ALERT_STING
            "capture_death" -> SfxType.CAPTURE_DEATH
            "crate_scrape" -> SfxType.CRATE_SCRAPE
            "alien_land" -> SfxType.ALIEN_LAND
            "alien_crawl" -> SfxType.ALIEN_CRAWL
            "alien_step" -> SfxType.ALIEN_STEP
            "soldier_radio" -> SfxType.SOLDIER_RADIO
            "soldier_boot" -> SfxType.SOLDIER_BOOT
            "camo_on" -> SfxType.CAMO_ON
            "gunshot" -> SfxType.GUNSHOT
            "door_slam" -> SfxType.DOOR_SLAM
            "fence_rattle" -> SfxType.FENCE_RATTLE
            "electric_arc" -> SfxType.ELECTRIC_ARC
            "link_enter" -> SfxType.LINK_ENTER
            "link_exit" -> SfxType.LINK_EXIT
            "lure_ping" -> SfxType.LURE_PING
            "overheat_warn" -> SfxType.OVERHEAT_WARN
            "explosion" -> SfxType.EXPLOSION
            "warp_zip" -> SfxType.WARP_ZIP
            "unlock_chime" -> SfxType.UNLOCK_CHIME
            "robot_step" -> SfxType.ROBOT_STEP
            "robot_chatter_idle" -> SfxType.ROBOT_CHATTER_IDLE
            "robot_chatter_ack" -> SfxType.ROBOT_CHATTER_ACK
            "robot_chatter_query" -> SfxType.ROBOT_CHATTER_QUERY
            else -> return
        }
        if (sfxQueue.size < 24) {
            sfxQueue.offer(SfxRequest(type, gain.coerceIn(0f, 1.5f), pan.coerceIn(-1f, 1f), rate.coerceIn(0.5f, 2.0f)))
        }
    }

    @Synchronized
    fun release() {
        running = false
        paused = true
        synchronized(activeDogStreams) { activeDogStreams.clear() }
        try { soundPool?.release() } catch (_: Exception) {}
        soundPool = null
        try { musicPlayer?.release() } catch (_: Exception) {}
        musicPlayer = null
        try { track?.pause() } catch (_: Exception) {}
        try { track?.flush() } catch (_: Exception) {}
        try { track?.release() } catch (_: Exception) {}
        track = null
        audioThread = null
    }

    private fun runAudioLoop() {
        val sampleRate = 24000
        val invSr = 1f / sampleRate
        val twoPi = (Math.PI * 2.0).toFloat()

        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(8192)
        val bufferBytes = (minBufBytes * 4).coerceAtLeast(24576)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(gameMusicAttrs)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.e("TheUnseenAudio", "AudioTrack creation failed: ${e.message}", e)
            running = false
            return
        }

        track = audioTrack
        try {
            audioTrack.play()
        } catch (e: Exception) {
            Log.e("TheUnseenAudio", "AudioTrack play() failed: ${e.message}", e)
            try { audioTrack.release() } catch (_: Exception) {}
            track = null
            running = false
            return
        }

        val framesPerChunk = 1536
        val pcm = ShortArray(framesPerChunk * 2)

        // Stereo cavern ping-pong delay line (~0.36s L, ~0.49s R)
        val delayLenL = (sampleRate * 0.36f).toInt()
        val delayLenR = (sampleRate * 0.49f).toInt()
        val delayL = FloatArray(delayLenL)
        val delayR = FloatArray(delayLenR)
        var dIdxL = 0
        var dIdxR = 0
        var delayLpL = 0f
        var delayLpR = 0f

        // Voice pool for polyphonic SFX
        val voices = Array(14) { ActiveVoice() }

        // Continuous synthesis state
        var timeSec = 0.0
        var smoothTension = 0f
        var smoothPursuit = 0f
        var smoothProx = 0f
        var smoothOutdoor = 0f
        var smoothDuck = 1f
        var hbCyclePhase = 0f
        var rainLpL = 0f
        var rainHpL = 0f
        var rainLpR = 0f
        var rainHpR = 0f

        // Drone & alien pad phases
        var pSub1 = 0f
        var pSub2 = 0f
        var pSubFifth = 0f
        val padFreqs = floatArrayOf(164.81f, 246.94f, 293.66f, 369.99f, 493.88f) // E3, B3, D4, F#4, B4 (dark alien Em9)
        val padPhases = FloatArray(padFreqs.size)
        val padLfoRates = floatArrayOf(0.071f, 0.053f, 0.089f, 0.043f, 0.061f)
        val padPan = floatArrayOf(-0.45f, 0.35f, -0.25f, 0.55f, -0.60f)

        // Distant alien bio-resonance call state
        var alienCallTimer = 3.5f
        var alienCallActive = false
        var alienCallAge = 0f
        var alienCallDur = 4.2f
        var alienCallBaseFreq = 220f
        var alienCallPan = 0f
        var alienCallPhase = 0f
        var alienCallModPhase = 0f

        // Tension & pursuit oscillators
        var pTensionBow = 0f
        var pPursuitBass = 0f
        var noiseLp = 0f
        var rngState = 0x13579BDF

        while (running) {
            if (paused) {
                try { Thread.sleep(40) } catch (_: InterruptedException) {}
                continue
            }

            // Drain incoming SFX requests into voice pool
            while (true) {
                val req = sfxQueue.poll() ?: break
                val v = voices.firstOrNull { !it.active } ?: voices[0]
                v.active = true
                v.type = req.type
                v.gain = req.gain
                v.panL = ((1f - req.pan) * 0.5f).coerceIn(0.15f, 1f)
                v.panR = ((1f + req.pan) * 0.5f).coerceIn(0.15f, 1f)
                v.rate = req.rate
                v.age = 0f
                v.phase = 0f
                v.phase2 = 0f
                v.lpState = 0f
                v.duration = when (req.type) {
                    SfxType.DRIP_ECHO -> 0.28f
                    SfxType.ALARM_DISTANT -> 2.10f
                    SfxType.SWITCH_THROW -> 0.22f
                    SfxType.DOOR_HYDRAULIC -> 1.45f
                    SfxType.ALERT_STING -> 1.15f
                    SfxType.CAPTURE_DEATH -> 1.35f
                    SfxType.CRATE_SCRAPE -> 0.35f
                    SfxType.ALIEN_LAND -> 0.22f
                    SfxType.ALIEN_CRAWL -> 0.14f
                    SfxType.ALIEN_STEP -> 0.11f
                    SfxType.SOLDIER_RADIO -> 0.45f
                    SfxType.SOLDIER_BOOT -> 0.14f
                    SfxType.CAMO_ON -> 0.52f
                    SfxType.GUNSHOT -> 0.58f
                    SfxType.DOOR_SLAM -> 0.68f
                    SfxType.FENCE_RATTLE -> 0.34f
                    SfxType.ELECTRIC_ARC -> 0.42f
                    SfxType.LINK_ENTER -> 0.38f
                    SfxType.LINK_EXIT -> 0.28f
                    SfxType.LURE_PING -> 0.55f
                    SfxType.OVERHEAT_WARN -> 1.15f
                    SfxType.EXPLOSION -> 1.15f
                    SfxType.WARP_ZIP -> 0.46f
                    SfxType.UNLOCK_CHIME -> 0.36f
                    SfxType.ROBOT_STEP -> 0.14f
                    SfxType.ROBOT_CHATTER_IDLE -> 0.62f
                    SfxType.ROBOT_CHATTER_ACK -> 0.38f
                    SfxType.ROBOT_CHATTER_QUERY -> 0.50f
                }
            }

            val mVol = safeUnit(masterVolume, 0.92f)
            val aVol = safeUnit(ambientVolume, 0.85f)
            val sVol = safeUnit(sfxVolume, 0.96f)
            val duckTarget = if (silenceTimer > 0f) 0.12f else 1.0f

            for (i in 0 until framesPerChunk) {
                timeSec += invSr
                val t = timeSec.toFloat()

                // Smooth mix envelopes
                smoothTension += (targetTension - smoothTension) * 0.0004f
                smoothPursuit += (targetPursuit - smoothPursuit) * 0.0008f
                smoothProx += (targetProximity - smoothProx) * 0.0005f
                smoothOutdoor += (targetOutdoorMix - smoothOutdoor) * 0.0003f
                smoothDuck += (duckTarget - smoothDuck) * 0.0012f

                // Fast xorshift white noise [-1, 1]
                rngState = rngState xor (rngState shl 13)
                rngState = rngState xor (rngState ushr 17)
                rngState = rngState xor (rngState shl 5)
                val white = (rngState and 0xFFFF) / 32768f - 1f
                // Deep cavern air rumble (heavy lowpass)
                noiseLp += (white - noiseLp) * 0.014f

                // -------------------------------------------------------------
                // 1. DEEP SUBTERRANEAN ALIEN DRONE (detuned E1 + B1 + air)
                // -------------------------------------------------------------
                val drift = sin(t * 0.13f) * 0.45f
                pSub1 = (pSub1 + (41.20f + drift * 0.3f) * invSr) % 1f
                pSub2 = (pSub2 + (41.52f - drift * 0.25f) * invSr) % 1f
                pSubFifth = (pSubFifth + (61.74f + drift * 0.2f) * invSr) % 1f

                val sub1 = sin(pSub1 * twoPi)
                val sub2 = sin(pSub2 * twoPi + sub1 * 0.35f) // subtle FM alien warmth
                val sub5 = sin(pSubFifth * twoPi) * (0.35f + 0.25f * sin(t * 0.17f))
                val droneL = (sub1 * 0.13f + sub2 * 0.11f + sub5 * 0.07f + noiseLp * 0.14f)
                val droneR = (sub2 * 0.13f + sub1 * 0.11f + sub5 * 0.07f + noiseLp * 0.13f)

                // -------------------------------------------------------------
                // 2. EERIE ETHEREAL ALIEN GLASS / CHOIR HARMONIC PADS
                // -------------------------------------------------------------
                var padL = 0f
                var padR = 0f
                for (k in padFreqs.indices) {
                    val vib = 1f + sin(t * (0.45f + k * 0.11f)) * 0.0045f
                    padPhases[k] = (padPhases[k] + padFreqs[k] * vib * invSr) % 1f
                    val swell = 0.5f + 0.5f * sin(t * padLfoRates[k] * twoPi + k * 1.4f)
                    val env = swell * swell * 0.036f
                    val sig = sin(padPhases[k] * twoPi) + 0.22f * sin(padPhases[k] * twoPi * 2.01f)
                    val p = padPan[k]
                    padL += sig * env * (0.6f - p * 0.4f)
                    padR += sig * env * (0.6f + p * 0.4f)
                }

                // -------------------------------------------------------------
                // 3. DISTANT ALIEN BIO-RESONANCE CALL (echoing cavern shimmer)
                // -------------------------------------------------------------
                var sendL = 0f
                var sendR = 0f
                if (!alienCallActive) {
                    alienCallTimer -= invSr
                    if (alienCallTimer <= 0f) {
                        alienCallActive = true
                        alienCallAge = 0f
                        alienCallDur = 3.2f + ((rngState and 0xFF) / 255f) * 2.6f
                        val scale = floatArrayOf(185.0f, 220.0f, 246.94f, 277.18f, 329.63f)
                        alienCallBaseFreq = scale[(rngState ushr 8) and 3]
                        alienCallPan = ((rngState ushr 12) and 0xFF) / 128f - 1f
                        alienCallTimer = 9.5f + ((rngState ushr 4) and 0xFF) / 255f * 9.0f
                    }
                } else {
                    alienCallAge += invSr
                    val u = alienCallAge / alienCallDur
                    if (u >= 1f) {
                        alienCallActive = false
                    } else {
                        val env = sin(u * Math.PI.toFloat()).pow(1.6f) * 0.13f
                        // Eerie slow pitch glide downward then slight upward tail
                        val pitchGlide = 1f - 0.18f * sin(u * Math.PI.toFloat() * 0.85f)
                        val freq = alienCallBaseFreq * pitchGlide
                        alienCallModPhase = (alienCallModPhase + freq * 1.49f * invSr) % 1f
                        alienCallPhase = (alienCallPhase + freq * invSr) % 1f
                        val fm = sin(alienCallModPhase * twoPi) * (1.2f * env * 6f)
                        val callSig = sin(alienCallPhase * twoPi + fm) * env
                        sendL += callSig * (0.5f - alienCallPan * 0.45f)
                        sendR += callSig * (0.5f + alienCallPan * 0.45f)
                    }
                }

                // -------------------------------------------------------------
                // 4. CONTINUOUS LIVING HEARTBEAT (very faint baseline -> louder near guards)
                //    + DYNAMIC TENSION & PURSUIT MUSIC
                // -------------------------------------------------------------
                var musicL = 0f
                var musicR = 0f

                // Phase-coherent lub-dub heartbeat always running (audible 58-85 Hz chest thump + 2nd harmonic)
                val hbIntensity = max(smoothProx, smoothPursuit * 0.95f)
                val hbRateHz = 0.96f + hbIntensity * 0.92f // ~58 BPM resting -> ~113 BPM right next to a guard
                hbCyclePhase = (hbCyclePhase + hbRateHz * invSr) % 1f
                // Lub (first thump) + Dub (second thump ~0.22 cycle later)
                val lubEnv = exp(-hbCyclePhase * 18f)
                val lubPh = hbCyclePhase * 420f // ~67 Hz fundamental
                val lub = lubEnv * (sin(lubPh) * 0.75f + sin(lubPh * 2f) * 0.35f)
                val dubT = max(0f, hbCyclePhase - 0.22f)
                val dub = if (hbCyclePhase >= 0.22f) {
                    val dubEnv = exp(-dubT * 22f)
                    val dubPh = dubT * 370f // ~59 Hz fundamental
                    dubEnv * (sin(dubPh) * 0.75f + sin(dubPh * 2f) * 0.32f) * 0.72f
                } else 0f
                // Very faint at rest (0.065), swells strongly as you get closer to a guard (up to ~0.58)
                val hbGain = 0.065f + (hbIntensity * hbIntensity) * 0.52f
                val hbSig = (lub + dub) * hbGain
                musicL += hbSig
                musicR += hbSig

                if (smoothTension > 0.01f) {
                    // Dissonant tritone bowed-metal swell
                    pTensionBow = (pTensionBow + (116.54f + sin(t * 1.7f) * 1.8f) * invSr) % 1f // Bb2 tritone against E
                    val bow = (sin(pTensionBow * twoPi) + 0.4f * sin(pTensionBow * twoPi * 3f)) * 0.14f
                    val tMix = bow * smoothTension
                    musicL += tMix
                    musicR += tMix
                }
                if (smoothPursuit > 0.01f) {
                    // Urgent dark industrial/alien 8th-note sub-pulse
                    val pulsePhase = (t * 4.5f) % 1f
                    val pulseEnv = exp(-pulsePhase * 6.5f)
                    pPursuitBass = (pPursuitBass + 55.0f * invSr) % 1f
                    val bass = tanh((sin(pPursuitBass * twoPi) * 2.2f).toDouble()).toFloat() * pulseEnv * 0.28f * smoothPursuit
                    musicL += bass
                    musicR += bass
                }

                // -------------------------------------------------------------
                // 5. POLYPHONIC PROCEDURAL SFX VOICES
                // -------------------------------------------------------------
                var sfxL = 0f
                var sfxR = 0f
                for (v in voices) {
                    if (!v.active) continue
                    v.age += invSr
                    val u = v.age / v.duration
                    if (u >= 1f) {
                        v.active = false
                        continue
                    }
                    val sample = renderVoice(v, u, invSr, twoPi, white) * v.gain
                    val vl = sample * v.panL
                    val vr = sample * v.panR
                    sfxL += vl
                    sfxR += vr
                    // Send cavern-echoed SFX into delay line
                    if (v.type == SfxType.DRIP_ECHO || v.type == SfxType.ALARM_DISTANT || v.type == SfxType.ALERT_STING ||
                        v.type == SfxType.GUNSHOT || v.type == SfxType.EXPLOSION || v.type == SfxType.LURE_PING) {
                        sendL += vl * 0.65f
                        sendR += vr * 0.65f
                    } else if (v.type == SfxType.ROBOT_CHATTER_IDLE || v.type == SfxType.ROBOT_CHATTER_ACK || v.type == SfxType.ROBOT_CHATTER_QUERY) {
                        sendL += vl * 0.36f
                        sendR += vr * 0.36f
                    }
                }

                // Gentle warm exterior rain bed (low-passed, never harsh static hiss!)
                var rainL = 0f
                var rainR = 0f
                if (smoothOutdoor > 0.01f) {
                    val w2 = (((rngState ushr 7) xor rngState) and 0xFFFF) / 32768f - 1f
                    rainLpL += (white - rainLpL) * 0.09f
                    rainHpL += (rainLpL - rainHpL) * 0.018f
                    rainLpR += (w2 - rainLpR) * 0.09f
                    rainHpR += (rainLpR - rainHpR) * 0.018f
                    val gust = 0.82f + 0.18f * sin(t * 0.37f)
                    val rGain = 0.038f * smoothOutdoor * gust * aVol
                    rainL = (rainLpL - rainHpL) * rGain
                    rainR = (rainLpR - rainHpR) * rGain
                }

                // -------------------------------------------------------------
                // 6. STEREO CAVERN PING-PONG DELAY
                // -------------------------------------------------------------
                val dOutL = delayL[dIdxL]
                val dOutR = delayR[dIdxR]
                // Dampen highs in cavern echo
                delayLpL += (dOutL - delayLpL) * 0.16f
                delayLpR += (dOutR - delayLpR) * 0.16f
                delayL[dIdxL] = (sendL + delayLpR * 0.54f).coerceIn(-1f, 1f)
                delayR[dIdxR] = (sendR + delayLpL * 0.54f).coerceIn(-1f, 1f)
                dIdxL = (dIdxL + 1) % delayLenL
                dIdxR = (dIdxR + 1) % delayLenR

                // Blend crisp foley SFX + cavern ping-pong echo + subtle living heartbeat/pursuit tension + exterior rain!
                val rawL = (sfxL * sVol * 0.88f + dOutL * sVol * 0.50f + musicL * sVol * 0.46f * smoothDuck + rainL) * mVol * 0.94f
                val rawR = (sfxR * sVol * 0.88f + dOutR * sVol * 0.50f + musicR * sVol * 0.46f * smoothDuck + rainR) * mVol * 0.94f
                val outL = rawL / (1f + abs(rawL) * 0.65f)
                val outR = rawR / (1f + abs(rawR) * 0.65f)

                pcm[i * 2] = (outL * 26000f).toInt().coerceIn(-32767, 32767).toShort()
                pcm[i * 2 + 1] = (outR * 26000f).toInt().coerceIn(-32767, 32767).toShort()
            }

            try {
                audioTrack.write(pcm, 0, pcm.size)
            } catch (_: Exception) {
                break
            }
        }

        try { audioTrack.stop() } catch (_: Exception) {}
        try { audioTrack.release() } catch (_: Exception) {}
    }

    private fun renderVoice(v: ActiveVoice, u: Float, invSr: Float, twoPi: Float, white: Float): Float {
        return when (v.type) {
            SfxType.DRIP_ECHO -> {
                // Resonant hollow water droplet pitch-chirp upward
                val freq = (680f + u * 520f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                sin(v.phase * twoPi) * exp(-u * 11f) * 0.42f
            }
            SfxType.ALARM_DISTANT -> {
                // Muffled haunting subterranean klaxon sweep
                val env = sin(u * Math.PI.toFloat()).pow(0.7f)
                val freq = (320f - 90f * u) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val raw = sin(v.phase * twoPi) + 0.3f * sin(v.phase * twoPi * 2f)
                v.lpState += (raw - v.lpState) * 0.08f
                v.lpState * env * 0.28f
            }
            SfxType.SWITCH_THROW -> {
                // Heavy breaker clunk + brief high-voltage zap
                val freq = (140f - u * 80f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val clunk = sin(v.phase * twoPi) * exp(-u * 16f) * 0.55f
                val zap = white * exp(-u * 24f) * 0.35f
                clunk + zap
            }
            SfxType.DOOR_HYDRAULIC -> {
                // Pneumatic hiss + heavy low steel rumble
                val env = sin(u * Math.PI.toFloat())
                v.phase = (v.phase + 52f * v.rate * invSr) % 1f
                v.lpState += (white - v.lpState) * 0.14f
                (sin(v.phase * twoPi) * 0.32f + v.lpState * 0.38f) * env
            }
            SfxType.ALERT_STING -> {
                // Sharp cinematic horror brass/sub-drop sting
                val freq = (95f - u * 45f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                v.phase2 = (v.phase2 + (277f - u * 30f) * v.rate * invSr) % 1f
                val sub = sin(v.phase * twoPi) * exp(-u * 3.5f) * 0.55f
                val dissonant = sin(v.phase2 * twoPi) * exp(-u * 5.0f) * 0.30f
                sub + dissonant
            }
            SfxType.CAPTURE_DEATH -> {
                // Visceral impact + descending alien distortion
                val freq = (110f * exp(-u * 2.2f)) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val impact = tanh((sin(v.phase * twoPi) * 2.8f).toDouble()).toFloat() * exp(-u * 2.8f) * 0.65f
                v.lpState += (white - v.lpState) * 0.06f
                impact + v.lpState * exp(-u * 4.5f) * 0.45f
            }
            SfxType.CRATE_SCRAPE -> {
                // Gritty low metallic friction
                v.phase = (v.phase + 88f * v.rate * invSr) % 1f
                v.lpState += (white - v.lpState) * 0.12f
                (v.lpState * 0.45f + sin(v.phase * twoPi) * 0.15f) * sin(u * Math.PI.toFloat())
            }
            SfxType.ALIEN_LAND -> {
                val freq = (95f - u * 50f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                sin(v.phase * twoPi) * exp(-u * 14f) * 0.48f
            }
            SfxType.ALIEN_CRAWL -> {
                v.lpState += (white - v.lpState) * 0.18f
                v.lpState * exp(-u * 12f) * 0.25f
            }
            SfxType.ALIEN_STEP -> {
                v.phase = (v.phase + 115f * v.rate * invSr) % 1f
                v.lpState += (white - v.lpState) * 0.20f
                (sin(v.phase * twoPi) * 0.22f + v.lpState * 0.18f) * exp(-u * 18f)
            }
            SfxType.SOLDIER_RADIO -> {
                // Brief squelch burst
                v.phase = (v.phase + 1250f * v.rate * invSr) % 1f
                val env = sin(u * Math.PI.toFloat())
                (white * 0.25f + sin(v.phase * twoPi) * 0.12f) * env
            }
            SfxType.SOLDIER_BOOT -> {
                v.phase = (v.phase + (82f - u * 35f) * v.rate * invSr) % 1f
                sin(v.phase * twoPi) * exp(-u * 16f) * 0.45f
            }
            SfxType.CAMO_ON -> {
                // Shimmering optical-cloak alien phase-shift sweep
                val freq = (240f + u * 620f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                v.phase2 = (v.phase2 + freq * 1.505f * invSr) % 1f
                val env = sin(u * Math.PI.toFloat()).pow(0.8f)
                val shimmer = (sin(v.phase * twoPi) * 0.55f + sin(v.phase2 * twoPi) * 0.45f)
                shimmer * env * 0.34f
            }
            SfxType.GUNSHOT -> {
                // Sharp rifle crack + heavy low-end muzzle blast
                val crack = white * exp(-u * 26f) * 0.85f
                val freq = (135f * exp(-u * 4.5f)) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val boom = sin(v.phase * twoPi) * exp(-u * 8.5f) * 0.70f
                v.lpState += (white - v.lpState) * 0.14f
                val tail = v.lpState * exp(-u * 6.0f) * 0.45f
                (crack + boom + tail) * 0.85f
            }
            SfxType.DOOR_SLAM -> {
                // Massive steel blast-door impact thunder + metallic clang ring!
                val freq = (72f * exp(-u * 3.8f)) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                v.phase2 = (v.phase2 + 238f * v.rate * invSr) % 1f
                val thud = tanh((sin(v.phase * twoPi) * 3.0f).toDouble()).toFloat() * exp(-u * 4.8f) * 0.82f
                val clang = sin(v.phase2 * twoPi) * exp(-u * 9.5f) * 0.28f
                v.lpState += (white - v.lpState) * 0.16f
                val grit = v.lpState * exp(-u * 8.0f) * 0.50f
                (thud + clang + grit) * 0.90f
            }
            SfxType.FENCE_RATTLE -> {
                // Rapid metallic chain-link/kennel bar shake
                val mod = abs(sin(u * 28f))
                v.phase = (v.phase + 640f * v.rate * invSr) % 1f
                (white * 0.34f + sin(v.phase * twoPi) * 0.22f) * mod * exp(-u * 4.2f)
            }
            SfxType.ELECTRIC_ARC -> {
                // High-voltage arc-shock crackle & zap
                val buzz = sin(u * 140f) * 0.5f + 0.5f
                v.phase = (v.phase + (380f + buzz * 240f) * v.rate * invSr) % 1f
                (white * 0.45f + sin(v.phase * twoPi) * 0.38f) * exp(-u * 5.2f) * 0.78f
            }
            SfxType.LINK_ENTER -> {
                // Deep bio-electric neural lock-on harmonic sweep
                val freq = (220f + u * 440f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                v.phase2 = (v.phase2 + (freq * 1.498f) * invSr) % 1f
                val env = sin(u * Math.PI.toFloat()).pow(0.65f)
                (sin(v.phase * twoPi) * 0.45f + sin(v.phase2 * twoPi) * 0.30f) * env * 0.52f
            }
            SfxType.LINK_EXIT -> {
                // Soft descending disconnect shimmer
                val freq = (540f - u * 310f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                sin(v.phase * twoPi) * (1f - u) * 0.38f
            }
            SfxType.LURE_PING -> {
                // Sharp repeating industrial sonar/speaker chirp that lures enemies!
                val pulse = if ((u < 0.30f) || (u in 0.42f..0.72f)) 1f else 0.15f
                val freq = (980f + sin(u * 26f) * 140f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                (sin(v.phase * twoPi) * 0.65f + sin(v.phase * twoPi * 2f) * 0.25f) * pulse * exp(-u * 1.8f) * 0.58f
            }
            SfxType.OVERHEAT_WARN -> {
                // Escalating thermal capacitor whine + rapid warning clicks
                val freq = (280f + u * u * 1120f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val tick = if (sin(u * u * 62f) > 0.4f) 1.0f else 0.35f
                (sin(v.phase * twoPi) * 0.42f + white * 0.18f * u) * tick * (0.35f + 0.65f * u) * 0.62f
            }
            SfxType.EXPLOSION -> {
                // Massive industrial detonation sub-boom + crackling shrapnel tail
                val freq = (95f * exp(-u * 4.2f) + 28f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val boom = tanh((sin(v.phase * twoPi) * 3.4f).toDouble()).toFloat() * exp(-u * 2.8f) * 0.92f
                val crack = white * exp(-u * 10f) * 0.72f
                v.lpState += (white - v.lpState) * 0.08f
                val rumble = v.lpState * exp(-u * 2.2f) * 0.68f
                (boom + crack + rumble) * 0.95f
            }
            SfxType.WARP_ZIP -> {
                // Blazing high-voltage plasma travel sweep
                val freq = (190f + sin(u * Math.PI.toFloat()) * 1150f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val env = sin(u * Math.PI.toFloat()).pow(0.7f)
                (sin(v.phase * twoPi) * 0.48f + white * 0.36f) * env * 0.62f
            }
            SfxType.UNLOCK_CHIME -> {
                // Crisp double industrial green-light confirmation beep + latch clunk
                val freq = if (u < 0.48f) 660f * v.rate else 880f * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val env = if (u < 0.48f) sin((u / 0.48f) * Math.PI.toFloat()) else sin(((u - 0.48f) / 0.52f) * Math.PI.toFloat())
                val latch = white * exp(-u * 28f) * 0.32f
                sin(v.phase * twoPi) * env * 0.46f + latch
            }
            SfxType.ROBOT_STEP -> {
                // Servo hydraulic whir + metallic magnetic footstep clink
                val freq = (150f - u * 70f) * v.rate
                v.phase = (v.phase + freq * invSr) % 1f
                val servo = sin(v.phase * twoPi * 2.2f) * exp(-u * 12f) * 0.24f
                val clink = white * exp(-u * 22f) * 0.28f
                servo + clink
            }
            SfxType.ROBOT_CHATTER_IDLE -> {
                // Calm 3-syllable muffled vocoder telemetry murmur ("all clear" cadence, Abe's Exoddus feel)
                val sylEnv = when {
                    u in 0.04f..0.28f -> sin(((u - 0.04f) / 0.24f) * Math.PI.toFloat())
                    u in 0.34f..0.58f -> sin(((u - 0.34f) / 0.24f) * Math.PI.toFloat()) * 0.88f
                    u in 0.65f..0.90f -> sin(((u - 0.65f) / 0.25f) * Math.PI.toFloat()) * 0.72f
                    else -> 0f
                }
                val basePitch = when {
                    u < 0.31f -> 235f - (u / 0.31f) * 35f
                    u < 0.62f -> 265f - ((u - 0.31f) / 0.31f) * 55f
                    else -> 198f - ((u - 0.62f) / 0.38f) * 38f
                } * v.rate
                val formantF = when {
                    u < 0.31f -> 620f
                    u < 0.62f -> 490f
                    else -> 390f
                } * v.rate
                v.phase = (v.phase + basePitch * invSr) % 1f
                v.phase2 = (v.phase2 + formantF * invSr) % 1f
                // Soft buzzy robotic carrier amplitude-modulated by formant & gently muffled through commlink LP
                val carrier = sin(v.phase * twoPi) * 0.55f + sin(v.phase * twoPi * 2f) * 0.28f + sin(v.phase * twoPi * 3f) * 0.14f
                val formant = 0.55f + 0.45f * sin(v.phase2 * twoPi)
                val raw = carrier * formant * sylEnv
                v.lpState += (raw - v.lpState) * 0.26f
                val squelch = if (u < 0.035f || u > 0.94f) white * 0.09f * (1f - abs(u - 0.5f) * 1.9f).coerceAtLeast(0f) else 0f
                (v.lpState * 0.36f + squelch)
            }
            SfxType.ROBOT_CHATTER_ACK -> {
                // Brief quiet 2-tone muted acknowledgement chirp (robot-to-robot response)
                val sylEnv = when {
                    u in 0.05f..0.40f -> sin(((u - 0.05f) / 0.35f) * Math.PI.toFloat())
                    u in 0.50f..0.88f -> sin(((u - 0.50f) / 0.38f) * Math.PI.toFloat()) * 0.85f
                    else -> 0f
                }
                val pitch = (if (u < 0.45f) 250f else 210f) * v.rate
                val formantF = (if (u < 0.45f) 540f else 430f) * v.rate
                v.phase = (v.phase + pitch * invSr) % 1f
                v.phase2 = (v.phase2 + formantF * invSr) % 1f
                val carrier = sin(v.phase * twoPi) * 0.58f + sin(v.phase * twoPi * 2f) * 0.26f
                val raw = carrier * (0.55f + 0.45f * sin(v.phase2 * twoPi)) * sylEnv
                v.lpState += (raw - v.lpState) * 0.24f
                v.lpState * 0.34f
            }
            SfxType.ROBOT_CHATTER_QUERY -> {
                // Subtle curious 2-syllable rising inflection on suspicion/investigate
                val sylEnv = when {
                    u in 0.04f..0.34f -> sin(((u - 0.04f) / 0.30f) * Math.PI.toFloat())
                    u in 0.42f..0.86f -> sin(((u - 0.42f) / 0.44f) * Math.PI.toFloat())
                    else -> 0f
                }
                val pitch = (if (u < 0.38f) 215f + u * 80f else 235f + (u - 0.38f) * 195f) * v.rate
                val formantF = (if (u < 0.38f) 460f else 690f) * v.rate
                v.phase = (v.phase + pitch * invSr) % 1f
                v.phase2 = (v.phase2 + formantF * invSr) % 1f
                val carrier = sin(v.phase * twoPi) * 0.52f + sin(v.phase * twoPi * 2f) * 0.30f + sin(v.phase * twoPi * 3f) * 0.12f
                val raw = carrier * (0.50f + 0.50f * sin(v.phase2 * twoPi)) * sylEnv
                v.lpState += (raw - v.lpState) * 0.28f
                val click = if (u < 0.03f) white * 0.08f else 0f
                v.lpState * 0.35f + click
            }
        }
    }
}
