package com.tirzadona.bobtv

import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var retries = 0
    private var seeked = false
    private var curTitle = ""
    private var curUrl = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)

        val url = intent.getStringExtra("url") ?: ""
        val title = intent.getStringExtra("title") ?: ""
        val streamId = intent.getStringExtra("stream_id") ?: ""
        val resumePos = intent.getLongExtra("pos", 0L)
        curUrl = url
        curTitle = title
        findViewById<TextView>(R.id.playerTitle).text = title

        val exo = ExoPlayer.Builder(this).build()
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && resumePos > 0 && !seeked) {
                    seeked = true
                    exo.seekTo(resumePos)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (retries < 2) {
                    retries++
                    Toast.makeText(this@PlayerActivity, "Reconectando... ($retries/2)", Toast.LENGTH_SHORT).show()
                    exo.prepare()
                    exo.play()
                } else {
                    Toast.makeText(this@PlayerActivity, "Nao consegui abrir este stream. Tenta outro canal.", Toast.LENGTH_LONG).show()
                }
            }
        })
        val view = findViewById<PlayerView>(R.id.playerView)
        view.player = exo
        if (url.isNotBlank()) {
            exo.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
            exo.prepare()
            exo.playWhenReady = true
        }
        player = exo

        // EPG agora/próximo (só canais ao vivo Xtream): avisa no comecinho do vídeo.
        if (streamId.isNotBlank()) {
            Thread {
                try {
                    val s = SessionStore.load(this)
                    if (s != null && s.mode == "xtream") {
                        val epg = Xtream.epgNowNext(s, streamId)
                        if (epg.isNotEmpty()) {
                            val sb = StringBuilder()
                            sb.append("AGORA: ").append(epg[0].title)
                            if (epg.size > 1) sb.append("\nA SEGUIR: ").append(epg[1].title)
                            runOnUiThread {
                                Toast.makeText(this, sb.toString(), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                } catch (e: Exception) {
                    // EPG é enfeite: se falhar, o vídeo segue normal.
                }
            }.start()
        }
    }

    override fun onPause() {
        super.onPause()
        player?.let { p ->
            val d = p.duration
            ContinueStore.save(this, curTitle, curUrl, p.currentPosition, if (d > 0) d else 0L)
        }
        player?.pause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
