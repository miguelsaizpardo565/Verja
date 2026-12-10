package com.saizpardo.portero

import android.net.Uri
import android.os.Bundle
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity

class VideoPlayerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_player)

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Vídeo de llamada"
        val streamUrl = intent.getStringExtra(EXTRA_STREAM_URL).orEmpty()

        findViewById<TextView>(R.id.tvPlayerTitle).text = title

        if (streamUrl.isBlank()) {
            Toast.makeText(this, "URL de vídeo no válida", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val videoView = findViewById<VideoView>(R.id.videoView).apply {
            setMediaController(MediaController(this@VideoPlayerActivity).also {
                it.setAnchorView(this)
            })
            setOnPreparedListener { mp ->
                mp.start()
            }
            setOnErrorListener { _, what, extra ->
                Toast.makeText(
                    this@VideoPlayerActivity,
                    "No se pudo reproducir el vídeo ($what/$extra)",
                    Toast.LENGTH_LONG
                ).show()
                true
            }
            setVideoURI(Uri.parse(streamUrl))
            requestFocus()
        }
    }

    companion object {
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_STREAM_URL = "extra_stream_url"
    }
}