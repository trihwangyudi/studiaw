package com.example.render

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri

class AudioPreviewPlayer(private val context: Context) {
  private var player: MediaPlayer? = null
  private var currentUri: Uri? = null

  fun start(uri: Uri, looping: Boolean, onComplete: () -> Unit = {}) {
    stop()
    try {
      val mp = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        )
        setDataSource(context, uri)
        isLooping = looping
        setOnCompletionListener {
          if (!looping) {
            stop()
            onComplete()
          }
        }
        prepare()
        start()
      }
      player = mp
      currentUri = uri
    } catch (_: Exception) {
      stop()
      onComplete()
    }
  }

  fun stop() {
    player?.let { mp ->
      try {
        if (mp.isPlaying) mp.stop()
      } catch (_: Exception) {
      }
      try {
        mp.release()
      } catch (_: Exception) {
      }
    }
    player = null
    currentUri = null
  }
}
