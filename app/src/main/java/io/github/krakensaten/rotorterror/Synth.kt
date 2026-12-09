/* Real-time synthesizer: every effect, the rotor and the score are generated
 * sample by sample; the game ships no audio files.
 * SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

const val MUSIC_OFF = 0
const val MUSIC_TITLE = 1
const val MUSIC_FLIGHT = 2
const val MUSIC_BOSS = 3
const val MUSIC_HANGAR = 4

class Synth {
    @Volatile var enabled = true
    @Volatile var mode = MUSIC_OFF
    @Volatile var sector = 0
    @Volatile var rotor = 0f
    @Volatile var load = 0f

    private val queue = AtomicIntegerArray(64)
    @Volatile private var written = 0
    @Volatile private var thread: Thread? = null
    private var read = 0

    private val rate = 48000
    private val inv = 1f / rate
    private val tau = (2 * PI).toFloat()

    // Effect voices.
    private val voices = 18
    private val vType = IntArray(voices) { -1 }
    private val vTime = FloatArray(voices)
    private val vPan = FloatArray(voices)
    private val vPhase = FloatArray(voices)
    private val vLow = FloatArray(voices)
    private val length = FloatArray(EV_COUNT).also {
        it[EV_GUN] = .07f; it[EV_LAUNCH] = .45f; it[EV_BOOM] = .6f; it[EV_BIGBOOM] = 1.4f
        it[EV_SALVAGE] = .17f; it[EV_DEFLECT] = .24f; it[EV_HULL] = .36f; it[EV_POWER] = .42f
        it[EV_WAVE_CLEAR] = 1.1f; it[EV_BOSS_WARN] = 1.5f; it[EV_BUY] = .32f; it[EV_DENY] = .2f
        it[EV_DEATH] = 1.7f; it[EV_DART] = .5f; it[EV_UI] = .05f; it[EV_HIT] = .04f
    }
    private var seed = 22222

    // Rotor.
    private var rotorGain = 0f; private var rotorPhase = 0f; private var rotorLow = 0f; private var thrum = 0f

    // Sequencer.
    private val roots = arrayOf(intArrayOf(45, 41, 48, 43), intArrayOf(50, 46, 43, 45), intArrayOf(40, 48, 45, 47))
    private val minor = arrayOf(booleanArrayOf(true, false, false, false), booleanArrayOf(true, false, true, false),
        booleanArrayOf(true, false, true, false))
    private var step = 0; private var stepSamples = 0; private var gain = 0f; private var playing = MUSIC_OFF
    private var bassPhase = 0f; private var bassFreq = 110f; private var bassAge = 9f; private var bassLow = 0f
    private var arpPhase = 0f; private var arpFreq = 440f; private var arpAge = 9f
    private val padPhase = FloatArray(6); private val padFreq = FloatArray(6); private var padLow = 0f; private var padGain = 0f
    private var kickAge = 9f; private var kickPhase = 0f; private var hatAge = 9f; private var hatLow = 0f
    private var snareAge = 9f; private var snarePhase = 0f
    private val delay = FloatArray(16384); private var delayAt = 0

    /** Called from the game thread; one writer, one reader, no locks. */
    fun play(event: Int, pan: Float) {
        if (!enabled || thread == null) return
        val i = written
        queue.set(i and 63, event or (((pan * 100f).toInt() + 100) shl 8))
        written = i + 1
    }

    fun start() {
        if (thread != null) return
        read = written
        thread = Thread({ run() }, "rotor-synth").also { it.start() }
    }

    fun stop() {
        val t = thread ?: return
        thread = null
        t.join(400)
    }

    private fun noise(): Float {
        seed = seed * 1103515245 + 12345
        return ((seed ushr 9) and 0xffff) / 32768f - 1f
    }

    private fun note(midi: Int) = 440f * 2f.pow((midi - 69) / 12f)

    private fun run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val frames = 240
        val minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(max(minimum, frames * 4 * 3))
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { thread = null; return }
        if (track.state != AudioTrack.STATE_INITIALIZED) { track.release(); thread = null; return }
        val buffer = ShortArray(frames * 2)
        val me = Thread.currentThread()
        track.play()
        var master = 0f
        while (thread === me) {
            drain()
            val target = if (enabled) 1f else 0f
            for (i in 0 until frames) {
                master += (target - master) * .0008f
                var left = 0f; var right = 0f
                for (v in 0 until voices) {
                    if (vType[v] < 0) continue
                    val s = effect(v)
                    left += s * (1f - max(0f, vPan[v]) * .7f)
                    right += s * (1f + min(0f, vPan[v]) * .7f)
                }
                val r = rotorSample()
                left += r; right += r
                val wet = music()
                left += musicDry + wet * .35f; right += musicDry + wet
                left *= master; right *= master
                buffer[i * 2] = (clip(left) * 30000f).toInt().toShort()
                buffer[i * 2 + 1] = (clip(right) * 30000f).toInt().toShort()
            }
            if (track.write(buffer, 0, buffer.size) < 0) break
        }
        try { track.pause(); track.flush() } catch (_: Exception) {}
        track.release()
    }

    private fun clip(v: Float): Float {
        val x = v.coerceIn(-1.5f, 1.5f)
        return x - x * x * x * (4f / 27f)
    }

    private fun drain() {
        while (read != written) {
            val packed = queue.get(read and 63)
            read++
            val type = packed and 0xff
            if (type >= EV_COUNT) continue
            var slot = -1; var oldest = -1f
            for (v in 0 until voices) {
                if (vType[v] < 0) { slot = v; break }
                // Rapid fire replaces itself rather than starving the important sounds.
                if (vType[v] == type && (type == EV_GUN || type == EV_HIT || type == EV_SALVAGE) && vTime[v] > .03f) { slot = v; break }
                val progress = vTime[v] / length[vType[v]]
                if (progress > oldest) { oldest = progress; slot = v }
            }
            vType[slot] = type; vTime[slot] = 0f; vPhase[slot] = 0f; vLow[slot] = 0f
            vPan[slot] = ((packed ushr 8) - 100) / 100f
        }
    }

    private fun arpeggio(t: Float, v: Int, each: Float, a: Float, b: Float, c: Float, d: Float): Float {
        val index = min(3, (t / each).toInt())
        val f = when (index) { 0 -> a; 1 -> b; 2 -> c; else -> d }
        val local = t - index * each
        vPhase[v] += f * inv
        val p = vPhase[v] - floor(vPhase[v])
        val tone = sin(p * tau) + .3f * sin(p * tau * 3f) + .15f * sin(p * tau * 2f)
        return tone * exp(-local * (if (index == 3) 5f else 9f)) * min(1f, local * 400f)
    }

    private fun effect(v: Int): Float {
        val type = vType[v]
        val t = vTime[v]
        vTime[v] = t + inv
        if (t >= length[type]) { vType[v] = -1; return 0f }
        when (type) {
            EV_GUN -> {
                vPhase[v] += (760f * exp(-t * 42f) + 130f) * inv
                val square = if (vPhase[v] - floor(vPhase[v]) < .5f) 1f else -1f
                vLow[v] += (noise() - vLow[v]) * .5f
                return (square * .4f + vLow[v] * .7f) * exp(-t * 62f) * .13f
            }
            EV_HIT -> return (noise() * .5f + sin(t * tau * 2300f)) * exp(-t * 130f) * .07f
            EV_LAUNCH -> {
                vPhase[v] += (160f + 950f * t) * inv
                vLow[v] += (noise() - vLow[v]) * min(.6f, .05f + t * 1.4f)
                return (sin(vPhase[v] * tau) * .3f + vLow[v] * .9f) * min(1f, t * 60f) * exp(-t * 6.5f) * .3f
            }
            EV_BOOM, EV_BIGBOOM -> {
                val big = type == EV_BIGBOOM
                val decay = if (big) 3f else 7f
                vLow[v] += (noise() - vLow[v]) * ((if (big) .2f else .28f) * exp(-t * decay * .9f) + .015f)
                vPhase[v] += ((if (big) 78f else 100f) * exp(-t * 7f) + 36f) * inv
                return (vLow[v] * 2.2f + sin(vPhase[v] * tau) * .9f) * exp(-t * decay) * min(1f, t * 500f) * if (big) .62f else .4f
            }
            EV_SALVAGE -> {
                val f = if (t < .055f) 1318.5f else 1975.5f
                return (sin(t * tau * f) + .3f * sin(t * tau * f * 2f)) * exp(-t * 20f) * .1f
            }
            EV_POWER -> return arpeggio(t, v, .08f, 659.3f, 830.6f, 987.8f, 1318.5f) * .15f
            EV_BUY -> return arpeggio(t, v, .07f, 784f, 987.8f, 1174.7f, 1568f) * .15f
            EV_WAVE_CLEAR -> return arpeggio(t, v, .13f, 523.3f, 659.3f, 784f, 1046.5f) * .2f
            EV_DEFLECT -> return (sin(t * tau * 520f) * sin(t * tau * 1330f) * exp(-t * 15f) * .3f
                + noise() * exp(-t * 90f) * .14f)
            EV_HULL -> {
                vPhase[v] += (88f * exp(-t * 9f) + 42f) * inv
                vLow[v] += (noise() - vLow[v]) * .22f
                return sin(vPhase[v] * tau) * exp(-t * 9f) * .55f + vLow[v] * exp(-t * 17f) * .55f
            }
            EV_BOSS_WARN -> {
                val f = if (t % .5f < .25f) 466.2f else 349.2f
                vPhase[v] += f * inv
                val saw = (vPhase[v] - floor(vPhase[v])) * 2f - 1f
                vLow[v] += (saw - vLow[v]) * .2f
                val gate = if (t % .25f < .2f) 1f else 0f
                return vLow[v] * gate * .17f * min(1f, (1.5f - t) * 8f)
            }
            EV_DENY -> {
                vPhase[v] += 104f * inv
                return (if (vPhase[v] - floor(vPhase[v]) < .5f) 1f else -1f) * .09f * min(1f, (.2f - t) * 40f)
            }
            EV_DEATH -> {
                vPhase[v] += (420f * exp(-t * 2.4f) + 40f) * inv
                val saw = (vPhase[v] - floor(vPhase[v])) * 2f - 1f
                vLow[v] += (saw + noise() * .8f - vLow[v]) * .12f
                return vLow[v] * exp(-t * 1.8f) * .45f
            }
            EV_DART -> {
                vPhase[v] += (300f + 2200f * t * t * 4f) * inv
                val saw = (vPhase[v] - floor(vPhase[v])) * 2f - 1f
                vLow[v] += (saw - vLow[v]) * .3f
                return vLow[v] * min(1f, t * 8f) * min(1f, (.5f - t) * 20f) * .09f
            }
            else -> return sin(t * tau * 1100f) * exp(-t * 90f) * .1f
        }
    }

    private fun rotorSample(): Float {
        rotorGain += (rotor - rotorGain) * .0003f
        if (rotorGain < .002f) return 0f
        val weight = load
        rotorPhase += (19f + 5f * weight) * inv
        if (rotorPhase > 1f) rotorPhase -= 1f
        val pulse = exp(-rotorPhase * 6.5f)
        rotorLow += (noise() - rotorLow) * (.07f + .05f * weight)
        thrum += (54f + 9f * weight) * inv
        if (thrum > 1f) thrum -= 1f
        return (rotorLow * pulse * 1.1f + sin(thrum * tau) * (.35f + .65f * pulse) * .16f) * rotorGain * (.2f + .07f * weight)
    }

    private var musicDry = 0f

    private fun trigger() {
        val m = playing
        val driving = m == MUSIC_FLIGHT || m == MUSIC_BOSS
        val s = sector % 3
        val bar = (step / 16) % 4
        val root = roots[s][bar]
        val third = if (minor[s][bar]) 3 else 4
        val beat = step % 16
        if (beat == 0) {
            val chord = intArrayOf(root + 12, root + 12 + third, root + 19)
            for (i in 0 until 3) {
                padFreq[i * 2] = note(chord[i]) * 1.004f
                padFreq[i * 2 + 1] = note(chord[i]) * .996f
            }
        }
        if (driving) {
            if (beat % 2 == 0) {
                val up = beat % 8 == 6 || (m == MUSIC_BOSS && beat % 4 == 2)
                bassFreq = note(root - 12 + if (up) 12 else if (beat == 12) 7 else 0); bassAge = 0f
            }
            if (beat % 4 == 0) { kickAge = 0f; kickPhase = 0f }
            if (beat % 8 == 4) { snareAge = 0f; snarePhase = 0f }
            if (beat % 2 == 1 || m == MUSIC_BOSS) hatAge = 0f
        } else if (beat % 8 == 0) {
            bassFreq = note(root - 12); bassAge = 0f
        }
        val every = if (driving) 1 else 2
        if (beat % every == 0) {
            val pattern = (beat / every) % 8
            val offset = when (pattern) { 0 -> 0; 1 -> third; 2 -> 7; 3 -> 12; 4 -> 7; 5 -> 12 + third; 6 -> 12; else -> 7 }
            if (!(driving && pattern == 3 && bar % 2 == 1)) { arpFreq = note(root + 24 + offset); arpAge = 0f }
        }
    }

    /** Returns the delayed (wet) signal; the dry mix is left in [musicDry]. */
    private fun music(): Float {
        val want = mode
        if (playing != want && gain < .004f) { playing = want; step = 0; stepSamples = 0 }
        gain += ((if (playing == want && want != MUSIC_OFF) 1f else 0f) - gain) * .00012f
        if (playing == MUSIC_OFF || gain < .001f) { musicDry = 0f; return 0f }
        val bpm = when (playing) { MUSIC_BOSS -> 132f; MUSIC_FLIGHT -> 120f; MUSIC_HANGAR -> 96f; else -> 104f }
        val perStep = (rate * 15f / bpm).toInt()
        if (stepSamples <= 0) { trigger(); step++; stepSamples = perStep }
        stepSamples--
        val driving = playing == MUSIC_FLIGHT || playing == MUSIC_BOSS

        bassPhase += bassFreq * inv; if (bassPhase > 1f) bassPhase -= 1f
        val bassEnv = exp(-bassAge * (if (driving) 7f else 2.2f)); bassAge += inv
        bassLow += ((bassPhase * 2f - 1f) - bassLow) * (.03f + .11f * bassEnv)
        val bass = (bassLow + sin(bassPhase * tau) * .6f) * bassEnv * .26f

        arpPhase += arpFreq * inv; if (arpPhase > 1f) arpPhase -= 1f
        val arpEnv = exp(-arpAge * 13f) * min(1f, arpAge * 900f); arpAge += inv
        val triangle = abs(arpPhase * 4f - 2f) - 1f
        val arp = (triangle + (if (arpPhase < .3f) .35f else -.35f)) * arpEnv * .12f

        var pad = 0f
        for (i in 0 until 6) {
            padPhase[i] += padFreq[i] * inv; if (padPhase[i] > 1f) padPhase[i] -= 1f
            pad += padPhase[i] * 2f - 1f
        }
        padGain += ((if (driving) .028f else .05f) - padGain) * .0002f
        padLow += (pad - padLow) * (if (playing == MUSIC_BOSS) .09f else .045f)
        val padOut = padLow * padGain

        var drums = 0f
        if (kickAge < .3f) {
            kickPhase += (150f * exp(-kickAge * 32f) + 46f) * inv
            drums += sin(kickPhase * tau) * exp(-kickAge * 11f) * .5f
        }
        if (snareAge < .25f) {
            snarePhase += 190f * inv
            drums += (noise() * exp(-snareAge * 24f) * .2f + sin(snarePhase * tau) * exp(-snareAge * 34f) * .16f)
        }
        if (hatAge < .08f) {
            val n = noise(); hatLow += (n - hatLow) * .35f
            drums += (n - hatLow) * exp(-hatAge * 85f) * .09f
        }
        kickAge += inv; snareAge += inv; hatAge += inv

        val span = min(delay.size - 1, perStep * 3)
        val tap = delay[(delayAt - span + delay.size) and (delay.size - 1)]
        delay[delayAt] = arp + tap * .42f
        delayAt = (delayAt + 1) and (delay.size - 1)
        musicDry = (bass + padOut + drums + arp * .8f) * gain * .8f
        return tap * gain * .7f
    }
}
