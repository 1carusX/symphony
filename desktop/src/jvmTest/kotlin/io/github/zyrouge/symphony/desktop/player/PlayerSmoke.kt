package io.github.zyrouge.symphony.desktop.player

import java.net.URI
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean

fun main(args: Array<String>) {
    // Windows 的 java.exe 解析命令行时可能丢失中文。验收入口用 ASCII 文件 URI 传递真实路径。
    val verify = args.firstOrNull() == "--verify-uri"
    val file = if (verify) Path.of(URI.create(args[1])) else Path.of(args[0]).toAbsolutePath().normalize()
    val started = AtomicBoolean()
    val player = VlcjAudioPlayer(onStateChanged = { state ->
        if (state is PlaybackState.Playing) started.set(true)
        println("state=$state")
    })
    try {
        if (verify) player.setVolume(0)
        player.play(file)
        repeat(200) {
            Thread.sleep(100)
            val state = player.state
            if (state is PlaybackState.Ended || state is PlaybackState.Failed) {
                println("final state=$state positionMs=${player.positionMs()} durationMs=${player.durationMs()}")
                if (verify) {
                    check(started.get() && state is PlaybackState.Ended) { "安装包内的播放器未能完整播放测试文件" }
                }
                return
            }
            if (it % 10 == 0) {
                println("tick positionMs=${player.positionMs()} durationMs=${player.durationMs()} state=$state")
            }
        }
        check(!verify) { "安装包播放测试超时" }
        player.pause()
        println("paused state=${player.state}")
        Thread.sleep(500)
        player.resume()
        println("resumed state=${player.state}")
        Thread.sleep(1000)
        player.stop()
        println("stopped state=${player.state}")
    } finally {
        player.close()
    }
}
