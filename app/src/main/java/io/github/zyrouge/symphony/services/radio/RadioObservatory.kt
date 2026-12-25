package io.github.zyrouge.symphony.services.radio

import io.github.zyrouge.symphony.Symphony
import io.github.zyrouge.symphony.utils.EventUnsubscribeFn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class RadioObservatory(private val symphony: Symphony) {
    private var updateSubscriber: EventUnsubscribeFn? = null
    private var playbackPositionUpdateSubscriber: EventUnsubscribeFn? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()
    private val _playbackPosition = MutableStateFlow(RadioPlayer.PlaybackPosition.zero)
    val playbackPosition = _playbackPosition.asStateFlow()
    private val _queueIndex = MutableStateFlow(-1)
    val queueIndex = _queueIndex.asStateFlow()
    private val _queue = MutableStateFlow(emptyList<String>())
    val queue = _queue.asStateFlow()
    // 详情页按来源顺序定位同曲的第几次出现，队列面板仍按实际播放顺序展示。
    private val _originalQueue = MutableStateFlow(emptyList<String>())
    val originalQueue = _originalQueue.asStateFlow()
    private val _originalIndex = MutableStateFlow(-1)
    val originalIndex = _originalIndex.asStateFlow()
    private val _queueSource = MutableStateFlow<String?>(null)
    val queueSource = _queueSource.asStateFlow()
    private val _loopMode = MutableStateFlow(RadioQueue.LoopMode.None)
    val loopMode = _loopMode.asStateFlow()
    private val _shuffleMode = MutableStateFlow(false)
    val shuffleMode = _shuffleMode.asStateFlow()
    private val _sleepTimer = MutableStateFlow<Radio.SleepTimer?>(null)
    val sleepTimer = _sleepTimer.asStateFlow()
    private val _pauseOnCurrentSongEnd = MutableStateFlow(false)
    val pauseOnCurrentSongEnd = _pauseOnCurrentSongEnd.asStateFlow()
    private val _speed = MutableStateFlow(RadioPlayer.DEFAULT_SPEED)
    val speed = _speed.asStateFlow()
    private val _persistedSpeed = MutableStateFlow(RadioPlayer.DEFAULT_SPEED)
    val persistedSpeed = _persistedSpeed.asStateFlow()
    private val _pitch = MutableStateFlow(RadioPlayer.DEFAULT_PITCH)
    val pitch = _pitch.asStateFlow()
    private val _persistedPitch = MutableStateFlow(RadioPlayer.DEFAULT_PITCH)
    val persistedPitch = _persistedPitch.asStateFlow()

    fun start() {
        updateSubscriber = symphony.radio.onUpdate.subscribe { event ->
            when (event) {
                Radio.Events.Player.Seeked -> emitPlaybackPosition()
                is Radio.Events.Player -> emitIsPlaying()
                is Radio.Events.Queue.IndexChanged -> emitQueueIndex()
                is Radio.Events.Queue -> emitQueue()
                Radio.Events.QueueOption.LoopModeChanged -> emitLoopMode()
                Radio.Events.QueueOption.ShuffleModeChanged -> emitShuffleMode()
                Radio.Events.QueueOption.SleepTimerChanged -> emitSleepTimer()
                Radio.Events.QueueOption.SpeedChanged -> emitSpeed()
                Radio.Events.QueueOption.PitchChanged -> emitPitch()
                Radio.Events.QueueOption.PauseOnCurrentSongEndChanged -> emitPauseOnCurrentSongEnd()
            }
        }
        playbackPositionUpdateSubscriber = symphony.radio.onPlaybackPositionUpdate.subscribe {
            emitPlaybackPosition()
        }
    }

    fun destroy() {
        updateSubscriber?.invoke()
        playbackPositionUpdateSubscriber?.invoke()
    }

    private fun emitIsPlaying() = _isPlaying.update {
        symphony.radio.isPlaying
    }

    private fun emitPlaybackPosition() = _playbackPosition.update {
        symphony.radio.currentPlaybackPosition ?: RadioPlayer.PlaybackPosition.zero
    }

    private fun emitQueueIndex() {
        _queueIndex.value = symphony.radio.queue.currentSongIndex
        _originalIndex.value = symphony.radio.queue.currentOriginalIndex
    }

    private fun emitLoopMode() = _loopMode.update {
        symphony.radio.queue.currentLoopMode
    }

    private fun emitShuffleMode() = _shuffleMode.update {
        symphony.radio.queue.currentShuffleMode
    }

    private fun emitSleepTimer() = _sleepTimer.update {
        symphony.radio.sleepTimer
    }

    private fun emitSpeed() {
        _speed.update { symphony.radio.currentSpeed }
        _persistedSpeed.update { symphony.radio.persistedSpeed }
    }

    fun emitPitch() {
        _pitch.update { symphony.radio.currentPitch }
        _persistedPitch.update { symphony.radio.persistedPitch }
    }


    private fun emitPauseOnCurrentSongEnd() = _pauseOnCurrentSongEnd.update {
        symphony.radio.pauseOnCurrentSongEnd
    }

    private fun emitQueue() {
        val queue = symphony.radio.queue
        val current = ArrayList(queue.currentQueue)
        _queue.value = current
        _originalQueue.value = if (queue.originalQueue == current) current else ArrayList(queue.originalQueue)
        emitQueueIndex()
        _queueSource.update {
            symphony.radio.queue.currentSource
        }
    }
}
