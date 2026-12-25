package io.github.zyrouge.symphony.desktop.ui.adapters

import io.github.zyrouge.symphony.desktop.library.DesktopLibrary
import io.github.zyrouge.symphony.desktop.library.DesktopSession
import io.github.zyrouge.symphony.desktop.library.DesktopSessionStore
import io.github.zyrouge.symphony.desktop.library.LibraryScan
import io.github.zyrouge.symphony.desktop.ui.clearDesktopArtworkCache
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 各次扫描的结果在界面线程上提交。切换目录或关闭窗口时，旧任务不能再更新曲库。 */
internal class DesktopSessionController(
    private val scope: CoroutineScope,
    private val library: DesktopUiLibraryController,
    private val playback: DesktopUiPlaybackController,
    private val store: DesktopSessionStore,
    private val initial: DesktopSession,
    private val checkpointIntervalMs: Long = 10_000L,
    private val scan: suspend (Path) -> LibraryScan = { directory ->
        val context = currentCoroutineContext()
        DesktopLibrary.scan(directory, checkActive = { context.ensureActive() })
    },
) {
    private var scanJob: Job? = null
    private val _root = MutableStateFlow<Path?>(null)
    val root = _root.asStateFlow()
    private val _unavailable = MutableStateFlow<Path?>(null)
    val unavailable = _unavailable.asStateFlow()
    private var lastSaved = initial
    private var closed = false

    init {
        require(checkpointIntervalMs > 0L)
        playback.setVolume(initial.volume)
    }

    private val checkpoints = scope.launch {
        while (isActive) {
            delay(checkpointIntervalMs)
            val current = snapshot() ?: continue
            withContext(Dispatchers.IO) { persist(current) }
        }
    }

    fun start(directory: Path?) {
        (directory ?: initial.root)?.let(::load)
    }

    fun dismissError() {
        _unavailable.value = null
    }

    fun load(directory: Path) {
        if (closed) return
        scanJob?.cancel()
        dismissError()
        library.beginScan()
        scanJob = scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { scan(directory) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                // 可移动介质在读取中断开时，仍保留上一次成功扫描的曲库和队列。
                null
            }
            ensureActive()
            if (result == null || result.unavailableReason != null) {
                library.endScan()
                _unavailable.value = result?.root ?: directory
                return@launch
            }
            val previous = root.value
            clearDesktopArtworkCache()
            library.updateTracks(result.tracks)
            when {
                previous == null && initial.root == result.root -> playback.restore(initial.playback)
                previous != null && previous != result.root -> playback.stop()
                previous == result.root -> playback.reconcileLibrary()
            }
            _root.value = result.root
        }
    }

    private fun snapshot(): DesktopSession? = root.value?.let {
        DesktopSession(it, playback.snapshot(), library.favorites.value, playback.volume.value)
    }

    // 退出前最后一次写入必须排在后台检查点之后，避免旧状态覆盖新状态。
    @Synchronized
    private fun persist(session: DesktopSession?, closing: Boolean = false) {
        if (closed) return
        if (session != null && session != lastSaved && store.save(session)) {
            lastSaved = session
        }
        closed = closing
    }

    fun close() {
        scanJob?.cancel()
        library.endScan()
        checkpoints.cancel()
        persist(snapshot(), closing = true)
    }
}
