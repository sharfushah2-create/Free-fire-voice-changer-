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
}

