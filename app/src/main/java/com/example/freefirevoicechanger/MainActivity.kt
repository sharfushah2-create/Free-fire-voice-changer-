package com.example.freefirevoicechanger

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.*
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.graphics.Color
import android.widget.*
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

class MainActivity : Activity() {

    private var recorder: AudioRecord? = null
    private var player: AudioTrack? = null
    private var audioThread: Thread? = null

    @Volatile private var running = false
    @Volatile private var selectedEffect = "NORMAL"

    private lateinit var status: TextView
    private lateinit var audioManager: AudioManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager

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
        status.text = "Select voice effect"
        status.textSize = 16f
        status.setTextColor(Color.WHITE)
        layout.addView(status)

        addEffectButton(layout, "NORMAL")
        addEffectButton(layout, "ROBOT")
        addEffectButton(layout, "MONSTER")
        addEffectButton(layout, "DEEP MALE")
        addEffectButton(layout, "ALIEN")

        val start = Button(this)
        start.text = "START LIVE VOICE"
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

    private fun addEffectButton(layout: LinearLayout, effect: String) {
        val button = Button(this)
        button.text = effect
        button.setOnClickListener {
            selectedEffect = effect
            status.text = "Selected: $effect"
        }
        layout.addView(button)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 100 &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startAudio()
        }
    }

    private fun startAudio() {
        if (running) return

        val rate = 44100

        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

            if (Build.VERSION.SDK_INT >= 31) {
                val bluetoothDevice =
                    audioManager.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }

                if (bluetoothDevice != null) {
                    audioManager.setCommunicationDevice(bluetoothDevice)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.startBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = true
            }

            val minIn = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            val minOut = AudioTrack.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            if (minIn <= 0 || minOut <= 0) {
                status.text = "Audio device unavailable"
                return
            }

            recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minIn * 2
            )

            player = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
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

            if (recorder?.state != AudioRecord.STATE_INITIALIZED ||
                player?.state != AudioTrack.STATE_INITIALIZED) {
                stopAudio()
                status.text = "Audio initialization failed"
                return
            }

            recorder?.startRecording()
            player?.play()

            running = true
            status.text = "LIVE VOICE ON: $selectedEffect"

            audioThread = thread {
                val buffer = ShortArray(1024)
                var phase = 0.0
                var lowPass = 0.0

                while (running) {
                    val count = recorder?.read(
                        buffer, 0, buffer.size
                    ) ?: 0

                    if (count > 0 && running) {
                        for (i in 0 until count) {
                            val input = buffer[i].toDouble() / 32768.0

                            phase += 2.0 * PI * 45.0 / rate
                            if (phase > 2.0 * PI) phase -= 2.0 * PI

                            val output = when (selectedEffect) {
                                "ROBOT" -> {
                                    input * sin(phase) * 1.8
                                }

                                "MONSTER" -> {
                                    lowPass += 0.12 * (input - lowPass)
                                    (lowPass * 2.8).coerceIn(-1.0, 1.0)
                                }

                                "DEEP MALE" -> {
                                    lowPass += 0.035 * (input - lowPass)
                                    lowPass * 1.7
                                }

                                "ALIEN" -> {
                                    input * sin(phase * 2.0) * 1.7
                                }

                                else -> input
                            }

                            val clipped = output.coerceIn(-1.0, 1.0)
                            buffer[i] = (clipped * 32767).toInt().toShort()
                        }

                        player?.write(buffer, 0, count)
                    }
                }
            }

        } catch (e: Exception) {
            stopAudio()
            status.text = "Audio error: ${e.message}"
        }
    }

    private fun stopAudio() {
        running = false

        try {
            recorder?.stop()
        } catch (_: Exception) {}

        try {
            audioThread?.join(500)
        } catch (_: Exception) {}

        audioThread = null

        try {
            recorder?.release()
        } catch (_: Exception) {}
        recorder = null

        try {
            player?.pause()
            player?.flush()
            player?.stop()
            player?.release()
        } catch (_: Exception) {}
        player = null

        if (::audioManager.isInitialized) {
            if (Build.VERSION.SDK_INT >= 31) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        }

        if (::status.isInitialized) {
            status.text = "Voice changer OFF"
        }
    }

    override fun onDestroy() {
        stopAudio()
        super.onDestroy()
    }
}0package com.example.freefirevoicechanger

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
}

