package com.example.render

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

object VideoAudioMuxer {

  data class ExportResult(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val hasAudio: Boolean,
    val locationLabel: String,
  )

  fun finalizeAndExport(
    context: Context,
    rawVideoBatches: List<File>,
    rawExt: String,
    audioConfig: AudioBundleConfig?,
    targetDurationSec: Int,
    width: Int,
    height: Int,
    fps: Int,
    onStatus: (Float, String) -> Unit,
  ): ExportResult {
    require(rawVideoBatches.isNotEmpty()) { "Tidak ada file batch video untuk digabungkan." }
    val safeName = "studiaw_${width}x${height}_${fps}fps_${System.currentTimeMillis() / 1000}"
    val isMp4 = rawExt.equals("mp4", ignoreCase = true)
    val hasAudioUri = audioConfig?.uri != null && isMp4

    val finalTempFile = File(context.cacheDir, "final_output.${if (hasAudioUri || isMp4) "mp4" else rawExt}")
    if (finalTempFile.exists()) finalTempFile.delete()

    var actuallyMergedAudio = false
    val targetDurationUs = targetDurationSec.coerceAtLeast(1) * 1_000_000L

    if (hasAudioUri) {
      val audioUri = audioConfig!!.uri!!
      val tempAacFile = File(context.cacheDir, "temp_audio_aac.m4a")
      if (tempAacFile.exists()) tempAacFile.delete()

      onStatus(0.15f, "Menyiapkan & mengonversi trek audio ke AAC…")
      val audioPrepared = prepareAacAudioTrack(
        context = context,
        audioUri = audioUri,
        outFile = tempAacFile,
        targetDurationUs = targetDurationUs,
        loopIfShorter = audioConfig.loopIfShorter,
        fadeOutEnd = audioConfig.fadeOutEnd,
        onProgress = { p -> onStatus(0.15f + p * 0.40f, "Memproses audio (${(p * 100).toInt()}%)…") },
      )

      if (audioPrepared) {
        val batchTxt = if (rawVideoBatches.size > 1) "${rawVideoBatches.size} batch video + audio" else "video + audio"
        onStatus(0.60f, "Menggabungkan $batchTxt menjadi MP4…")
        muxBatchesAndOptionalAudioMp4(
          videoBatches = rawVideoBatches,
          audioFile = tempAacFile,
          outFile = finalTempFile,
          targetDurationUs = targetDurationUs,
          fps = fps,
          onProgress = { p -> onStatus(0.60f + p * 0.30f, "Menyatukan trek (${(p * 100).toInt()}%)…") },
        )
        actuallyMergedAudio = true
      } else {
        onStatus(0.60f, "Trek audio tidak terbaca, menyatukan batch video saja…")
        muxBatchesAndOptionalAudioMp4(
          videoBatches = rawVideoBatches,
          audioFile = null,
          outFile = finalTempFile,
          targetDurationUs = targetDurationUs,
          fps = fps,
          onProgress = { p -> onStatus(0.60f + p * 0.30f, "Menyatukan batch video (${(p * 100).toInt()}%)…") },
        )
      }
      tempAacFile.delete()
    } else if (isMp4) {
      val msg = if (rawVideoBatches.size > 1) {
        "Menyatukan ${rawVideoBatches.size} batch menjadi 1 MP4…"
      } else {
        "Menyusun struktur MP4 standar…"
      }
      onStatus(0.45f, msg)
      muxBatchesAndOptionalAudioMp4(
        videoBatches = rawVideoBatches,
        audioFile = null,
        outFile = finalTempFile,
        targetDurationUs = targetDurationUs,
        fps = fps,
        onProgress = { p -> onStatus(0.45f + p * 0.45f, "Menyatukan batch MP4 (${(p * 100).toInt()}%)…") },
      )
    } else {
      rawVideoBatches.first().copyTo(finalTempFile, overwrite = true)
    }

    onStatus(0.92f, "Menyimpan hasil ke folder Movies…")
    val mimeType = if (finalTempFile.extension == "webm") "video/webm" else "video/mp4"
    val fullFileName = "$safeName.${finalTempFile.extension}"
    return saveToDeviceMovies(
      context = context,
      sourceFile = finalTempFile,
      fileName = fullFileName,
      mimeType = mimeType,
      hasAudio = actuallyMergedAudio,
    )
  }

  private fun muxBatchesAndOptionalAudioMp4(
    videoBatches: List<File>,
    audioFile: File?,
    outFile: File,
    targetDurationUs: Long,
    fps: Int,
    onProgress: (Float) -> Unit,
  ) {
    var vExtractor: MediaExtractor? = null
    val aExtractor = if (audioFile != null) MediaExtractor() else null
    var muxer: MediaMuxer? = null

    try {
      val firstExtractor = MediaExtractor()
      firstExtractor.setDataSource(videoBatches[0].absolutePath)
      val firstVIdx = findTrackIndex(firstExtractor, "video/")
      if (firstVIdx < 0) {
        firstExtractor.release()
        throw IllegalStateException("Trek video tidak ditemukan pada batch pertama.")
      }
      firstExtractor.selectTrack(firstVIdx)
      vExtractor = firstExtractor

      muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      val outVideoTrack = muxer.addTrack(firstExtractor.getTrackFormat(firstVIdx))

      var outAudioTrack = -1
      if (aExtractor != null && audioFile != null) {
        aExtractor.setDataSource(audioFile.absolutePath)
        val aIdx = findTrackIndex(aExtractor, "audio/")
        if (aIdx >= 0) {
          aExtractor.selectTrack(aIdx)
          outAudioTrack = muxer.addTrack(aExtractor.getTrackFormat(aIdx))
        }
      }

      muxer.start()

      val vBuf = ByteBuffer.allocate(1024 * 1024)
      val aBuf = ByteBuffer.allocate(256 * 1024)
      val info = MediaCodec.BufferInfo()

      val frameStepUs = (1_000_000.0 / fps.coerceAtLeast(1)).toLong().coerceAtLeast(1000L)
      var batchIdx = 0
      var batchPtsOffsetUs = 0L
      var lastWrittenVideoPtsUs = -1L

      var videoDone = false
      var audioDone = outAudioTrack < 0
      var lastReportedPct = -1f

      fun advanceToNextBatch(): Boolean {
        try { vExtractor?.release() } catch (_: Exception) {}
        vExtractor = null
        while (true) {
          batchIdx++
          if (batchIdx >= videoBatches.size) return false
          batchPtsOffsetUs = if (lastWrittenVideoPtsUs >= 0L) lastWrittenVideoPtsUs + frameStepUs else 0L
          val nextExt = MediaExtractor()
          nextExt.setDataSource(videoBatches[batchIdx].absolutePath)
          val vIdx = findTrackIndex(nextExt, "video/")
          if (vIdx >= 0) {
            nextExt.selectTrack(vIdx)
            if (nextExt.sampleTime >= 0L) {
              vExtractor = nextExt
              return true
            }
          }
          nextExt.release()
        }
      }

      while (!videoDone || !audioDone) {
        var vTime = Long.MAX_VALUE
        if (!videoDone) {
          var rawVTime = vExtractor?.sampleTime ?: -1L
          if (rawVTime < 0L) {
            if (!advanceToNextBatch()) {
              videoDone = true
            } else {
              rawVTime = vExtractor?.sampleTime ?: -1L
            }
          }
          if (!videoDone && rawVTime >= 0L) {
            vTime = maxOf(batchPtsOffsetUs + rawVTime, lastWrittenVideoPtsUs + 1L)
          }
        }

        val aTime = if (!audioDone && aExtractor != null) aExtractor.sampleTime else Long.MAX_VALUE
        if (!audioDone && (aTime < 0L || aTime > targetDurationUs)) {
          audioDone = true
        }
        if (videoDone && audioDone) break

        val writeVideo = !videoDone && (audioDone || vTime <= aTime)
        if (writeVideo) {
          val ext = vExtractor
          val size = ext?.readSampleData(vBuf, 0) ?: -1
          if (size < 0) {
            if (!advanceToNextBatch()) {
              videoDone = true
            }
          } else {
            info.offset = 0
            info.size = size
            info.presentationTimeUs = vTime
            info.flags = mapExtractorFlags(ext!!.sampleFlags)
            muxer.writeSampleData(outVideoTrack, vBuf, info)
            lastWrittenVideoPtsUs = vTime
            ext.advance()

            val totalApproxUs = maxOf(targetDurationUs, vTime)
            val pct = (vTime.toFloat() / totalApproxUs.toFloat()).coerceIn(0f, 1f)
            if (pct - lastReportedPct >= 0.04f) {
              lastReportedPct = pct
              onProgress(pct)
            }
          }
        } else if (!audioDone && aExtractor != null) {
          val size = aExtractor.readSampleData(aBuf, 0)
          if (size < 0) {
            audioDone = true
          } else {
            info.offset = 0
            info.size = size
            info.presentationTimeUs = aTime
            info.flags = mapExtractorFlags(aExtractor.sampleFlags)
            muxer.writeSampleData(outAudioTrack, aBuf, info)
            aExtractor.advance()
          }
        }
      }

      muxer.stop()
      onProgress(1f)
    } finally {
      try { muxer?.release() } catch (_: Exception) {}
      try { vExtractor?.release() } catch (_: Exception) {}
      try { aExtractor?.release() } catch (_: Exception) {}
    }
  }

  private fun prepareAacAudioTrack(
    context: Context,
    audioUri: Uri,
    outFile: File,
    targetDurationUs: Long,
    loopIfShorter: Boolean,
    fadeOutEnd: Boolean,
    onProgress: (Float) -> Unit,
  ): Boolean {
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(context, audioUri, null)
      val trackIdx = findTrackIndex(extractor, "audio/")
      if (trackIdx < 0) return false
      extractor.selectTrack(trackIdx)

      val inputFormat = extractor.getTrackFormat(trackIdx)
      val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return false

      // Fast path: already AAC and no fade-out requested
      if (mime == MediaFormat.MIMETYPE_AUDIO_AAC && !fadeOutEnd) {
        copyAacTrackDirectly(extractor, inputFormat, outFile, targetDurationUs, loopIfShorter, onProgress)
        return true
      }

      // Full decode -> optional fade-out -> AAC encode path (supports MP3, WAV, OGG, FLAC, Opus, M4A)
      transcodeAudioToAac(
        extractor = extractor,
        inputFormat = inputFormat,
        inputMime = mime,
        outFile = outFile,
        targetDurationUs = targetDurationUs,
        loopIfShorter = loopIfShorter,
        fadeOutEnd = fadeOutEnd,
        onProgress = onProgress,
      )
      return true
    } finally {
      try { extractor.release() } catch (_: Exception) {}
    }
  }

  private fun copyAacTrackDirectly(
    extractor: MediaExtractor,
    inputFormat: MediaFormat,
    outFile: File,
    targetDurationUs: Long,
    loopIfShorter: Boolean,
    onProgress: (Float) -> Unit,
  ) {
    var muxer: MediaMuxer? = null
    try {
      muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      val outTrack = muxer.addTrack(inputFormat)
      muxer.start()

      val buffer = ByteBuffer.allocate(256 * 1024)
      val info = MediaCodec.BufferInfo()
      var ptsOffsetUs = 0L
      var lastSamplePtsUs = 0L

      while (true) {
        val sampleSize = extractor.readSampleData(buffer, 0)
        if (sampleSize < 0) {
          if (loopIfShorter && lastSamplePtsUs + 23_220L < targetDurationUs) {
            ptsOffsetUs = lastSamplePtsUs + 23_220L
            extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            continue
          }
          break
        }
        val rawPts = extractor.sampleTime.coerceAtLeast(0L)
        val outPts = ptsOffsetUs + rawPts
        if (outPts > targetDurationUs) break
        lastSamplePtsUs = outPts

        info.offset = 0
        info.size = sampleSize
        info.presentationTimeUs = outPts
        info.flags = mapExtractorFlags(extractor.sampleFlags)
        muxer.writeSampleData(outTrack, buffer, info)
        onProgress((outPts.toFloat() / targetDurationUs.toFloat()).coerceIn(0f, 1f))
        extractor.advance()
      }
      muxer.stop()
      onProgress(1f)
    } finally {
      try { muxer?.release() } catch (_: Exception) {}
    }
  }

  private fun transcodeAudioToAac(
    extractor: MediaExtractor,
    inputFormat: MediaFormat,
    inputMime: String,
    outFile: File,
    targetDurationUs: Long,
    loopIfShorter: Boolean,
    fadeOutEnd: Boolean,
    onProgress: (Float) -> Unit,
  ) {
    val decoder = MediaCodec.createDecoderByType(inputMime)
    var encoder: MediaCodec? = null
    var muxer: MediaMuxer? = null

    try {
      decoder.configure(inputFormat, null, null, 0)
      decoder.start()

      var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
        inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      } else 44100
      var srcChannels = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
        inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      } else 2
      var encChannels = srcChannels.coerceIn(1, 2)

      fun ensureEncoderStarted(sr: Int, ch: Int): MediaCodec {
        encoder?.let { return it }
        val outChannels = ch.coerceIn(1, 2)
        val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, outChannels).apply {
          setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
          setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
          setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        enc.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        encoder = enc
        encChannels = outChannels
        return enc
      }

      val decInfo = MediaCodec.BufferInfo()
      val encInfo = MediaCodec.BufferInfo()
      var muxerTrack = -1
      var muxerStarted = false

      var inputDone = false
      var decoderDone = false
      var encoderDone = false
      var ptsOffsetUs = 0L
      var lastRawPtsUs = 0L
      var totalPcmFramesWritten = 0L
      val fadeDurationUs = min(1_500_000L, targetDurationUs / 3L)

      fun drainEncoder(endOfStream: Boolean) {
        val enc = encoder ?: return
        if (endOfStream) {
          val inIdx = enc.dequeueInputBuffer(10_000)
          if (inIdx >= 0) {
            enc.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
          }
        }
        while (true) {
          val outIdx = enc.dequeueOutputBuffer(encInfo, if (endOfStream) 10_000 else 0)
          when {
            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> break
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              if (!muxerStarted) {
                muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxerTrack = muxer!!.addTrack(enc.outputFormat)
                muxer!!.start()
                muxerStarted = true
              }
            }
            outIdx >= 0 -> {
              val outBuf = enc.getOutputBuffer(outIdx)
              if (outBuf != null && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && encInfo.size > 0 && muxerStarted) {
                outBuf.position(encInfo.offset)
                outBuf.limit(encInfo.offset + encInfo.size)
                muxer!!.writeSampleData(muxerTrack, outBuf, encInfo)
              }
              val eos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
              enc.releaseOutputBuffer(outIdx, false)
              if (eos) {
                encoderDone = true
                break
              }
            }
          }
        }
      }

      while (!encoderDone) {
        if (!inputDone) {
          val inIdx = decoder.dequeueInputBuffer(10_000)
          if (inIdx >= 0) {
            val inBuf = decoder.getInputBuffer(inIdx)!!
            val sampleSize = extractor.readSampleData(inBuf, 0)
            if (sampleSize < 0) {
              val estimatedEndUs = ptsOffsetUs + lastRawPtsUs + 24_000L
              if (loopIfShorter && estimatedEndUs < targetDurationUs) {
                ptsOffsetUs = estimatedEndUs
                lastRawPtsUs = 0L
                extractor.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                val nextSize = extractor.readSampleData(inBuf, 0)
                if (nextSize >= 0) {
                  val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                  lastRawPtsUs = rawPts
                  decoder.queueInputBuffer(inIdx, 0, nextSize, ptsOffsetUs + rawPts, 0)
                  extractor.advance()
                } else {
                  inputDone = true
                  decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                }
              } else {
                inputDone = true
                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              }
            } else {
              val rawPts = extractor.sampleTime.coerceAtLeast(0L)
              lastRawPtsUs = rawPts
              val pts = ptsOffsetUs + rawPts
              if (pts > targetDurationUs) {
                inputDone = true
                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
              } else {
                decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                extractor.advance()
              }
            }
          }
        }

        if (!decoderDone) {
          val outIdx = decoder.dequeueOutputBuffer(decInfo, 10_000)
          when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              val fmt = decoder.outputFormat
              if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
              }
              if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                srcChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
              }
              ensureEncoderStarted(sampleRate, srcChannels)
            }
            outIdx >= 0 -> {
              val outBuf = decoder.getOutputBuffer(outIdx)
              val enc = ensureEncoderStarted(sampleRate, srcChannels)
              if (outBuf != null && decInfo.size > 0) {
                outBuf.position(decInfo.offset)
                outBuf.limit(decInfo.offset + decInfo.size)

                // Copy & downmix/fade if needed, feeding encoder in chunks that fit encoder input buffer
                val shortCount = decInfo.size / 2
                val pcm = ShortArray(shortCount)
                outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)

                val frames = shortCount / srcChannels.coerceAtLeast(1)
                val outShorts = ShortArray(frames * encChannels)

                for (f in 0 until frames) {
                  val framePtsUs = (totalPcmFramesWritten * 1_000_000L) / sampleRate
                  if (framePtsUs > targetDurationUs) break
                  val gain = if (fadeOutEnd && fadeDurationUs > 0 && framePtsUs > targetDurationUs - fadeDurationUs) {
                    ((targetDurationUs - framePtsUs).toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                  } else 1f

                  for (c in 0 until encChannels) {
                    val srcVal = pcm[f * srcChannels + min(c, srcChannels - 1)]
                    outShorts[f * encChannels + c] = (srcVal * gain).toInt().coerceIn(-32768, 32767).toShort()
                  }
                  totalPcmFramesWritten++
                }

                val outBytes = ByteArray(outShorts.size * 2)
                ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(outShorts)

                var bytePos = 0
                var chunkPtsUs = ((totalPcmFramesWritten - frames) * 1_000_000L) / sampleRate
                while (bytePos < outBytes.size) {
                  val encInIdx = enc.dequeueInputBuffer(10_000)
                  if (encInIdx >= 0) {
                    val encInBuf = enc.getInputBuffer(encInIdx)!!
                    encInBuf.clear()
                    val chunkLen = min(encInBuf.remaining(), outBytes.size - bytePos)
                    encInBuf.put(outBytes, bytePos, chunkLen)
                    enc.queueInputBuffer(encInIdx, 0, chunkLen, chunkPtsUs, 0)
                    val framesInChunk = chunkLen / (2 * encChannels)
                    chunkPtsUs += (framesInChunk * 1_000_000L) / sampleRate
                    bytePos += chunkLen
                  }
                  drainEncoder(false)
                }

                val curPtsUs = (totalPcmFramesWritten * 1_000_000L) / sampleRate
                onProgress((curPtsUs.toFloat() / targetDurationUs.toFloat()).coerceIn(0f, 1f))
              }

              val decEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
              decoder.releaseOutputBuffer(outIdx, false)
              if (decEos || (totalPcmFramesWritten * 1_000_000L) / sampleRate >= targetDurationUs) {
                decoderDone = true
                drainEncoder(true)
              }
            }
            else -> drainEncoder(false)
          }
        } else {
          drainEncoder(true)
        }
      }
      if (muxerStarted) muxer?.stop()
      onProgress(1f)
    } finally {
      try { muxer?.release() } catch (_: Exception) {}
      try { encoder?.stop(); encoder?.release() } catch (_: Exception) {}
      try { decoder.stop(); decoder.release() } catch (_: Exception) {}
    }
  }

  private fun saveToDeviceMovies(
    context: Context,
    sourceFile: File,
    fileName: String,
    mimeType: String,
    hasAudio: Boolean,
  ): ExportResult {
    val sizeBytes = sourceFile.length()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, mimeType)
        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/studiaw inc")
        put(MediaStore.Video.Media.IS_PENDING, 1)
      }
      val resolver = context.contentResolver
      val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
      if (uri != null) {
        resolver.openOutputStream(uri)?.use { out ->
          sourceFile.inputStream().use { it.copyTo(out) }
        }
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        sourceFile.delete()
        return ExportResult(
          uri = uri,
          fileName = fileName,
          sizeBytes = sizeBytes,
          hasAudio = hasAudio,
          locationLabel = "Movies/studiaw inc/$fileName",
        )
      }
    }

    // Fallback for API 24-28 (no storage permission needed)
    val moviesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "studiaw inc")
    moviesDir.mkdirs()
    val dest = File(moviesDir, fileName)
    sourceFile.copyTo(dest, overwrite = true)
    sourceFile.delete()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
    return ExportResult(
      uri = uri,
      fileName = fileName,
      sizeBytes = sizeBytes,
      hasAudio = hasAudio,
      locationLabel = dest.absolutePath,
    )
  }

  private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
    for (i in 0 until extractor.trackCount) {
      val fmt = extractor.getTrackFormat(i)
      val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
      if (mime.startsWith(mimePrefix)) return i
    }
    return -1
  }

  private fun mapExtractorFlags(flags: Int): Int {
    var out = 0
    if ((flags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
      out = out or MediaCodec.BUFFER_FLAG_KEY_FRAME
    }
    return out
  }
}
