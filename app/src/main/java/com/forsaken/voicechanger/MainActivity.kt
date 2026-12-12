
package com.forsaken.voicechanger

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Bundle
import android.widget.*
import android.graphics.Color
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private val sampleRate = 44100
    private var recorder: AudioRecord? = null
    private var recording = false
    private var audioData = ByteArrayOutputStream()
    private var recordThread: Thread? = null

    private lateinit var status: TextView
    private lateinit var effect: Spinner

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 40, 28, 28)
            setBackgroundColor(Color.rgb(18, 18, 22))
        }

        val title = TextView(this).apply {
            text = "FORSAKEN VOICE CHANGER"
            textSize = 25f
            setTextColor(Color.rgb(220, 35, 45))
        }

        val subtitle = TextView(this).apply {
            text = "Измени свой голос!"
            textSize = 17f
            setTextColor(Color.WHITE)
        }

        effect = Spinner(this)
        val choices = listOf("Обычный", "Низкий голос", "Высокий голос")
        effect.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            choices
        )

        status = TextView(this).apply {
            text = "Готово к записи"
            textSize = 16f
            setTextColor(Color.WHITE)
        }

        val start = makeButton("НАЧАТЬ ЗАПИСЬ")
        val stop = makeButton("ОСТАНОВИТЬ")
        val play = makeButton("ПРОСЛУШАТЬ")

        start.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                    arrayOf(Manifest.permission.RECORD_AUDIO), 1
                )
            } else {
                startRecording()
            }
        }

        stop.setOnClickListener { stopRecording() }
        play.setOnClickListener { playRecording() }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(effect)
        layout.addView(status)
        layout.addView(start)
        layout.addView(stop)
        layout.addView(play)

        setContentView(layout)
    }

    private fun makeButton(textValue: String): Button {
        return Button(this).apply {
            text = textValue
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(150, 20, 30))
        }
    }

    private fun startRecording() {
        if (recording) return

        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (bufferSize <= 0) {
            status.text = "Ошибка микрофона"
            return
        }

        audioData = ByteArrayOutputStream()

        recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        recorder?.startRecording()
        recording = true
        status.text = "Идёт запись..."

        recordThread = thread {
            val buffer = ByteArray(bufferSize)

            while (recording) {
                val count = recorder?.read(buffer, 0, buffer.size) ?: 0
                if (count > 0) {
                    synchronized(audioData) {
                        audioData.write(buffer, 0, count)
                    }
                }
            }
        }
    }

    private fun stopRecording() {
        if (!recording) return

        recording = false
        recordThread?.join(500)
        recorder?.stop()
        recorder?.release()
        recorder = null

        status.text = "Запись сохранена в памяти приложения"
    }

    private fun playRecording() {
        if (recording) {
            status.text = "Сначала останови запись"
            return
        }

        val data = synchronized(audioData) {
            audioData.toByteArray()
        }

        if (data.isEmpty()) {
            status.text = "Сначала запиши голос"
            return
        }

        val rate = when (effect.selectedItemPosition) {
            1 -> 32000
            2 -> 52000
            else -> sampleRate
        }

        thread {
            try {
                val minSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(
                                android.media.AudioAttributes.USAGE_MEDIA
                            )
                            .setContentType(
                                android.media.AudioAttributes.CONTENT_TYPE_SPEECH
                            )
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                track.playbackRate = rate
                track.play()
                track.write(data, 0, data.size)
                track.stop()
                track.release()

                runOnUiThread {
                    status.text = "Готово!"
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Ошибка воспроизведения"
                }
            }
        }
    }

    override fun onDestroy() {
        if (recording) stopRecording()
        super.onDestroy()
    }
}
