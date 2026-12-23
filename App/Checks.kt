// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import awaui.kotlin.hosting.*
import AwAUI.Headless.HeadlessPlatform
import AwAUI.Headless.HeadlessStorageFile
import AwAUI.Size
import System.Threading.Thread
import Maru.Media.Tools

fun HeadlessPlatform.pump(until: () -> Boolean) {
    for (i in 0..2000) {
        RunFrame()
        if (until()) { RunFrame(); return }
        Thread.Sleep(15)
    }
    error("Timed out")
}

// Requires a test video with two audio tracks and a matching SRT. See Tests/run.sh.
fun testMedia(path: String, output: String, second: String?) {
    val s = Studio(true)
    try {
        headless(Home(s), Size(1120f, 750f), css, { s.attach(it) }) { host, platform ->
            platform.pump { s.version.isNotEmpty() || s.message.isNotEmpty() }
            check(s.version.isNotEmpty()) { s.message }
            println("FFmpeg ${s.version}")
            platform.HeadlessStorageProvider.EnqueueOpenFile(HeadlessStorageFile.FromTempPath(path))
            s.pickFiles()
            platform.pump { s.files.isNotEmpty() && !s.files[0].pending }
            val f = checkNotNull(s.selected?.media) { s.files[0].error }
            check(f.Count("a") == 2 && f.Count("v") == 1)
            println("Probe ${f.Name} · ${f.Duration} · ${f.Details}")
            check(f.Thumb.isNotEmpty())
            s.configureOutput(output)
            for (mode in Mode.entries) {
                s.changeMode(mode)
                if (mode == Mode.Extract || mode == Mode.Audio) s.options.track = 1
                s.preview()
                check(s.panel == "command") { s.message }
                s.panel = ""
                s.enqueue(false)
                check(s.message.isEmpty()) { s.message }
                if (mode == Mode.Subtitle) {
                    s.options.burn = false
                    s.options.container = "mkv"
                    s.enqueue(false)
                }
                if (mode == Mode.Video) {
                    s.options.preset(2)
                    s.options.fps = 30
                    s.enqueue(false)
                }
                if (mode == Mode.Mux) {
                    s.options.muxMode = 2
                    s.options.externalAudio = f.Path
                    s.options.container = "mkv"
                    s.enqueue(false)
                }
            }
            check(s.queue.size == 8) { "jobs ${s.queue.size} ${s.message}" }
            s.runQueue()
            platform.pump { s.unfinished == 0 }
            for (job in s.queue) {
                println("${job.status} ${job.target} · ${job.plan.description}")
                if (job.status != "done") println(job.command + "\n" + job.log)
            }
            check(s.queue.all { it.status == "done" && Tools.Exists(it.target) && it.percent == 100 })
            s.changeMode(Mode.Video)
            s.enqueue(true)
            val abort = checkNotNull(s.active)
            s.cancel(abort)
            platform.pump { s.active == null }
            check(abort.status == "cancelled" && !Tools.Exists(abort.target))
            s.options.rateMode = true
            s.options.videoRate = "0"
            s.enqueue(false)
            check(s.message.isNotEmpty() && s.waiting == 0)
            println("PASS media, queue, cancellation and validation")
            if (second != null) {
                val soft = s.queue.first { it.plan.mode == Mode.Subtitle && it.plan.ext == "mkv" }
                s.clearFinished()
                s.changeMode(Mode.Subtitle)
                s.reset()
                s.add(listOf(second, second, path))
                platform.pump { s.files.none { it.pending } }
                check(s.files.size == 2)
                s.enqueue(false)
                check(s.waiting == 2) { s.message }
                val collision = s.queue[0]
                check(collision.target != s.queue[1].target)
                // Another writer wins the destination between planning and execution.
                // File.Copy throws on conflict, so the test never replaces an existing file.
                System.IO.File.Copy(path, collision.target)
                s.runQueue()
                platform.pump { s.unfinished == 0 }
                check(collision.status == "failed" && collision.log.isNotBlank())
                check(s.queue[1].status == "done")
                s.retry(collision)
                platform.pump { s.unfinished == 0 }
                check(s.queue[0].target != collision.target && s.queue[0].status == "done")
                println("PASS batch, conflict, continuation and retry")
                s.clearFiles()
                s.clearFinished()
                s.add(listOf(soft.target))
                platform.pump { !s.files[0].pending }
                s.changeMode(Mode.Extract)
                s.options.stream = "s"
                s.options.track = 0
                s.enqueue(true)
                platform.pump { s.unfinished == 0 }
                check(s.queue.size == 1 && s.queue[0].status == "done") { s.message }
                check(System.IO.File.ReadAllText(s.queue[0].target).contains("AwA丸子头"))
                println("PASS subtitle round-trip")
            }
        }
    } finally { s.close() }
}
