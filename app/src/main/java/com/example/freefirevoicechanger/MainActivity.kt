package com.example.freefirevoicechanger

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.AudioManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import android.graphics.Color
import android.widget.Toast
import android.media.AudioAttributes
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    @Volatile private var running = false
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.gravity = Gravity.CENTER
        layout.setPadding(24, 24, 24, 24)
        layout.setBackgroundColor(Color.rgb(18, 18, 30))

        val title = TextView(this)
        title.text = "FREE FIRE VOICE CHANGER"
        title.textSize = 23f
        title.setTextColor(Color.WHITE)
        layout.addView(title)

        status = TextView(this)
        status.text = "Microphone test ready"
        status.setTextColor(Color.WHITE)
        layout.addView(status)

        val start = Button(this)
        start.text = "START MIC TEST"
        start.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
                startAudio()
            } else {
                requestPermissions(
                    arrayOf(Manifest.permission.RECORD_AUDIO), 100
                )
            }
        }
        layout.addView(start)

        val stop = Button(this)
        stop.text = "STOP"
        stop.setOnClickListener { stopAudio() }
        layout.addView(stop)

        setContentView(layout)
    }

    private fun startAudio() {
        if (running) return

        val rate = 44100
        val minIn = AudioRecord.getMinBufferSize(
            rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val minOut = AudioTrack.getMinBufferSize(
            rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minIn <= 0 || minOut <= 0) {
            status.text = "Audio device unavailable"
            return
        }

        recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            rate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minIn * 2
        )

        player = AudioTrack(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
            AudioFormat.Builder()
                .setSampleRate(rate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build(),
            minOut * 2,
            AudioTrack.MODE_STREAM,
            AudioManager.AUDIO_SESSION_ID_GENERATE
        )

        recorder?.startRecording()
        player?.play()
        running = true
        status.text = "Microphone monitoring ON"

        thread {
            val buffer = ShortArray(1024)
            while (running) {
                val count = recorder?.read(buffer, 0, buffer.size) ?: 0
                if (count > 0 && running) {
                    player?.write(buffer, 0, count)
                }
            }
        }
    }

    private fun stopAudio() {
        running = false
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        player?.stop()
        player?.release()
        player = null
        status.text = "Microphone monitoring OFF"
    }

    override fun onDestroy() {
        stopAudio()
        super.onDestroy()
    }
package com.example.freefirevoicechanger

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.AudioAttributes
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : Activity() {

    private val sampleRate = 44100
    @Volatile private var running = false
    @Volatile private var robotEnabled = true

    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    private var audioThread: Thread? = null
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(30, 40, 30, 40)
        }

        val heading = TextView(this).apply {
            text = "FREE FIRE VOICE CHANGER"
            textSize = 23f
            gravity = Gravity.CENTER
        }

        status = TextView(this).apply {
            text = "Robot Voice: ON"
            textSize = 19f
            gravity = Gravity.CENTER
            setPadding(10, 35, 10, 35)
        }

        val robotButton = Button(this).apply {
            text = "Robot Voice ON/OFF"
            setOnClickListener {
                robotEnabled = !robotEnabled
                status.text =
                    if (robotEnabled) "Robot Voice: ON"
                    else "Robot Voice: OFF"
            }
        }

        val startButton = Button(this).apply {
            text = "START"
            setOnClickListener {
                if (!running) {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) {
                        startAudio()
                    } else {
                        requestPermissions(
                            arrayOf(Manifest.permission.RECORD_AUDIO), 101
                        )
                    }
                }
            }
        }

        val stopButton = Button(this).apply {
            text = "STOP"
            setOnClickListener { stopAudio() }
        }

        layout.addView(heading)
        layout.addView(status)
        layout.addView(robotButton)
        layout.addView(startButton)
        layout.addView(stopButton)

        setContentView(layout)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startAudio()
        }
    }

    private fun startAudio() {
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBuffer <= 0) {
            status.text = "Audio device error"
            return
        }

        try {
            val bufferSize = minBuffer * 2

            val input = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            val output = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                bufferSize,
                AudioTrack.MODE_STREAM,
                AudioTrack.AUDIO_SESSION_ID_GENERATE
            )

            recorder = input
            player = output

            input.startRecording()
            output.play()
            running = true

            audioThread = thread {
                val buffer = ShortArray(1024)
                val processed = ShortArray(1024)
                var phase = 0.0
                val frequency = 35.0

                while (running) {
                    val count = input.read(buffer, 0, buffer.size)

                    if (count > 0) {
                        for (i in 0 until count) {
                            val original = buffer[i].toDouble()

                            if (robotEnabled) {
                                val carrier = sin(phase)
                                val robotic = original * carrier
                                val mixed = original * 0.35 + robotic * 0.65

                                processed[i] = mixed
                                    .toInt()
                                    .coerceIn(-32768, 32767)
                                    .toShort()

                                phase += 2.0 * PI * frequency / sampleRate
                                if (phase >= 2.0 * PI) phase -= 2.0 * PI
                            } else {
                                processed[i] = buffer[i]
                            }
                        }

                        output.write(
                            processed, 0, count,
                            AudioTrack.WRITE_BLOCKING
                        )
                    }
                }
            }

            status.text = "Microphone ON - Robot Voice Ready"

        } catch (e: Exception) {
            running = false
            status.text = "Audio error: ${e.message}"
            stopAudio()
        }
    }

    private fun stopAudio() {
        running = false

        try {
            recorder?.stop()
        } catch (_: Exception) {}

        try {
            audioThread?.join(500)
        } catch (_: InterruptedException) {}

        try {
            player?.stop()
        } catch (_: Exception) {}

        recorder?.release()
        player?.release()

        recorder = null
        player = null
        audioThread = null

        status.text = "Stopped"
    }

    override fun onDestroy() {
        stopAudio()
        super.onDestroy()
    }
}0
