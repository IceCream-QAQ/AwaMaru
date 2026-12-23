// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.UI.UIHost
import AwAUI.Platform.FilePickerOptions
import AwAUI.Platform.DataTransfer
import Maru.Media.*
import System.Threading.CancellationToken
import System.Threading.CancellationTokenSource
import awaui.kotlin.*

class Source(val path: String) {
    var media by state<MediaInfo?>(null)
    var error by state("")
    val pending: Boolean get() = media == null && error.isEmpty()
}

class Job(val number: Int, val plan: Plan, dest: String, val tools: Tools) {
    var target by state(dest)
    var status by state("waiting")
    var percent by state(0)
    var speed by state("")
    var log by state("")
    val command: String get() = plan.command(tools, target)
    val stateName: String get() = when (status) {
        "done" -> "已完成"
        "failed" -> "失败"
        "cancelled" -> "已取消"
        "running" -> "$percent%"
        "stopping" -> "正在停止"
        else -> "等待中"
    }
}

class Studio(val testing: Boolean = false) {
    private val prefs = if (testing) Preferences() else Preferences.Load()
    private var native: UIHost? = null
    val host: UIHost get() = checkNotNull(native)
    private val worker = Worker { action -> native?.Dispatcher?.Post(action) }
    var tools by state(Tools(prefs.ToolFolder))
    var version by state("")
    var mode by state(Mode.Video)
    private val configs = Mode.entries.map { Options() }.toMutableList()
    var options by state(configs[0])
    var output by state(prefs.OutputFolder)
    var files by state(listOf<Source>())
    var selected by state<Source?>(null)
    var queue by state(listOf<Job>())
    var focus by state<Job?>(null)
    var active by state<Job?>(null)
    var auto by state(false)
    private var token: CancellationTokenSource? = null
    private var nextId = 0
    var compact by state(false)
    var confirmClose by state(false)
    var closing = false
    var panel by state("")
    var message by state("")
    var notice by state("")
    var command by state("")
    var commandHint by state("")

    val waiting: Int get() = queue.count { it.status == "waiting" }
    val unfinished: Int get() = waiting + if (active == null) 0 else 1

    fun attach(ui: UIHost) {
        native = ui
        ui.FrameCompleted.subscribe { frame ->
            val small = frame.Root.ViewportSize.Height < 740f
            if (compact != small) compact = small
        }
        ui.Dispatcher?.Post {
            if (!testing) ui.TopLevel?.ClosingRequested?.subscribe { event ->
                if (!closing && unfinished > 0) {
                    event.Cancel = true
                    confirmClose = true
                }
            }
        }
        checkTools(tools, false)
    }
    fun close() {
        worker.Dispose()
        token?.Dispose()
        native = null
    }
    fun changeMode(newMode: Mode) {
        panel = ""
        mode = newMode
        options = configs[newMode.ordinal]
        message = ""
        notice = ""
    }
    fun reset() {
        options = Options()
        configs[mode.ordinal] = options
    }
    fun report(text: String) {
        notice = ""
        message = text
    }
    fun info(text: String) {
        notice = text
        message = ""
    }
    fun configureOutput(path: String) {
        output = path
        prefs.OutputFolder = path
        if (!testing) report(prefs.Save())
    }

    fun checkTools(candidate: Tools, persist: Boolean) {
        worker.CheckTools(candidate, { v ->
            tools = candidate
            version = v
            if (persist) {
                prefs.ToolFolder = if (candidate.DirectoryPath == Tools("").DirectoryPath) "" else candidate.DirectoryPath
                if (!testing) report(prefs.Save())
                if (message.isEmpty()) info("媒体工具已更新")
                for (f in files) if (f.error.isNotEmpty()) inspect(f)
            }
        }, { why ->
            if (!persist) version = ""
            report(Tools.ErrorText(why))
        })
    }

    fun pickFiles() {
        val request = FilePickerOptions()
        request.Title = "添加媒体文件"
        request.AllowMultiple = true
        request.Owner = host.Window
        worker.Receive(host.Platform.Files.OpenFilesAsync(request), { picked ->
            val paths = mutableListOf<String>()
            for (i in 0 until picked.Count)
                paths.add(picked[i].Path)
            if (paths.isNotEmpty()) add(paths)
        }, { report(it) })
    }
    fun pickExtra(subtitle: Boolean) {
        val request = FilePickerOptions()
        request.Title = if (subtitle) "选择字幕文件" else "选择音频文件"
        request.Owner = host.Window
        val opt = options
        worker.Receive(host.Platform.Files.OpenFileAsync(request), { file ->
            val path = file?.Path
            if (!path.isNullOrBlank()) {
                if (subtitle) opt.caption = path else opt.externalAudio = path
                report("")
            }
        }, { report(it) })
    }
    fun pickFolder(engine: Boolean) {
        val request = FilePickerOptions()
        request.Title = if (engine) "选择含 ffmpeg 和 ffprobe 的文件夹" else "选择输出文件夹"
        request.Owner = host.Window
        worker.Receive(host.Platform.Files.OpenFolderAsync(request), { folder ->
            val path = folder?.Path
            if (!path.isNullOrBlank()) {
                if (engine) checkTools(Tools(path), true) else configureOutput(path)
            }
        }, { report(it) })
    }
    fun drop(data: DataTransfer) {
        val paths = mutableListOf<String>()
        val files = data.Files
        for (i in 0 until files.Count) paths.add(files[i].Path)
        val urls = data.Uris
        if (paths.isEmpty()) for (i in 0 until urls.Count)
            if (urls[i].IsFile) paths.add(urls[i].LocalPath)
        if (paths.isNotEmpty()) add(paths)
    }
    fun copy(text: String) {
        worker.Receive(host.Platform.Clipboard.SetTextAsync(text), { ok ->
            if (ok) info("已复制到剪贴板") else report("无法写入剪贴板，请手动选中并复制")
        }, { report(it) })
    }
    fun reveal(path: String) {
        worker.Receive(host.Platform.Launcher.RevealAsync(path, CancellationToken.None), { ok ->
            if (!ok) report("无法定位文件，请检查输出路径")
        }, { report(it) })
    }

    fun add(paths: List<String>) {
        report("")
        val added = mutableListOf<Source>()
        val captions = paths.filter { Tools.Ext(it) in listOf("srt", "ass", "ssa", "vtt") }
        if (captions.isNotEmpty()) {
            changeMode(Mode.Subtitle)
            options.caption = if (captions.size == 1) captions.first() else ""
            if (captions.size > 1) info("已启用同名字幕匹配，请将字幕和视频放在同一目录")
        }
        for (path in paths) {
            if (path !in captions && files.none { it.path == path } && added.none { it.path == path }) {
                added.add(Source(path))
            }
        }
        if (added.isNotEmpty()) {
            files = files + added
            selected = added[0]
            for (item in added) inspect(item)
        }
    }
    private fun inspect(item: Source) {
        item.error = ""
        worker.Inspect(tools, item.path, { item.media = it }, { item.error = Tools.ErrorText(it) })
    }
    fun remove(item: Source) {
        files = files.filterNot { it === item }
        if (selected === item) selected = files.firstOrNull()
    }
    fun clearFiles() {
        files = emptyList()
        selected = null
        report("")
    }

    fun preview() {
        try {
            val source = selected ?: error("先添加文件，就能预览完整的 FFmpeg 命令")
            val media = source.media ?: error(source.error.ifEmpty { "正在读取媒体信息" })
            val plan = options.plan(mode, media, output)
            command = plan.command(tools, plan.target(queue.map { it.target }))
            commandHint = if (plan.overlay.isEmpty()) media.Name else
                "运行时会把 ${Tools.Name(plan.overlay)} 临时复制为 overlay.${Tools.Ext(plan.overlay)}"
            panel = "command"
            report("")
        } catch (e: Exception) { report(e.message ?: "无法生成命令") }
    }

    fun enqueue(startNow: Boolean) {
        try {
            require(tools.Ready) { "请先在设置中选择 FFmpeg 工具目录" }
            require(files.isNotEmpty()) { "请先添加媒体文件" }
            require(files.none { it.pending }) { "正在读取媒体信息，请稍候" }
            val additions = mutableListOf<Job>()
            val reserved = queue.map { it.target }.toMutableList()
            var first: Job? = null
            for (source in files) {
                val plan = try {
                    val media = source.media ?: error(source.error)
                    options.plan(mode, media, output)
                } catch (e: Exception) { error("${Tools.Name(source.path)} · ${e.message}") }
                val existing = queue.firstOrNull {
                    it.status in listOf("waiting", "running") && it.plan.args == plan.args &&
                        it.plan.overlay == plan.overlay && it.plan.folder == output && it.plan.ext == plan.ext &&
                        it.tools.DirectoryPath == tools.DirectoryPath && it.plan.mode == mode
                }
                val job = existing ?: Job(++nextId, plan, plan.target(reserved), tools)
                if (existing == null) {
                    additions.add(job)
                    reserved.add(job.target)
                }
                if (first == null) first = job
            }
            queue = queue + additions
            focus = first
            if (startNow) {
                panel = "queue"
                report("")
                runQueue()
            } else {
                info(if (additions.isEmpty()) "相同任务已在队列中" else "已加入 ${additions.size} 个任务")
                if (auto) advance()
            }
        } catch (e: Exception) { report(e.message ?: "请检查输入参数") }
    }
    fun runQueue() {
        auto = true
        advance()
    }
    private fun advance() {
        if (!auto || active != null) return
        val job = queue.firstOrNull { it.status == "waiting" }
        if (job == null) { auto = false; return }
        active = job
        focus = job
        job.status = "running"
        token = worker.Encode(job.tools, job.plan.args.toTypedArray(), job.target, job.plan.overlay, job.plan.file.Seconds,
            { percent, rate -> job.percent = percent; job.speed = rate },
            { status, text ->
                job.status = status
                job.log = text
                if (status == "done") job.percent = 100
                token?.Dispose()
                token = null
                active = null
                advance()
            })
    }
    fun cancel(job: Job) {
        if (job === active) {
            job.status = "stopping"
            token?.Cancel()
        } else if (job.status == "waiting") job.status = "cancelled"
    }
    fun retry(job: Job) {
        val replacement = Job(++nextId, job.plan, job.plan.target(queue.filterNot { it === job }.map { it.target }), tools)
        queue = queue.map { if (it === job) replacement else it }
        focus = replacement
        runQueue()
    }
    fun clearFinished() {
        queue = queue.filter { it.status == "waiting" || it === active }
        focus = active ?: queue.firstOrNull()
    }
}
