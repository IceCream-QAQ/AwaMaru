// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.Size
import AwAUI.UI.AppTheme
import Maru.Media.Tools
import awaui.kotlin.*
import awaui.kotlin.hosting.*

const val appName = "AwA丸子头"
const val windowWidth = 1140
const val windowHeight = 754

class Home(val s: Studio) : View() {
    override fun body() = ui {
        VStack {
            header(s)
            when (s.panel) {
                "queue" -> queueScreen(s)
                "settings" -> settingsScreen(s)
                "info", "command" -> detailsScreen(s)
                else -> HStack(18) {
                    sourceColumn(s)
                    inspector(s)
                }.padding(22).expanded().fillWidth().classes("area")
            }
            footer(s)
            Dialog("还有任务未完成", s::confirmClose) {
                Text("退出将取消未完成的任务。已导出的文件会保留。").foregroundColor(bodyColor)
                HStack(10) {
                    Spacer()
                    Button("继续处理") { s.confirmClose = false }
                    Button("取消任务并退出") {
                        s.closing = true
                        s.host.TopLevel?.Close()
                    }.classes("primary")
                }
            }
        }.fillWidth().fillHeight().background(paper).foregroundColor(ink).fontSize(14)
    }
}

private fun UiScope.header(s: Studio) {
    HStack(5) {
        HStack(9) {
            brand(43)
            Text(appName).fontSize(21).bold()
        }.css("margin-right:23px").fixed()
        for (tool in Mode.entries) {
            val current = s.panel == "" && s.mode == tool
            action(tool.glyph, tool.label, if (current) "tab current" else "tab", 18) {
                s.changeMode(tool)
            }.height(40).id("nav-${tool.name}")
        }
        Spacer()
        Button(action = {
            if (s.panel == "queue") s.changeMode(s.mode) else { s.report(""); s.panel = "queue" }
        }) {
            HStack(7) {
                glyph("list-video", 19)
                Text("任务队列")
                if (s.unfinished > 0) countBadge(s.unfinished)
            }.center()
        }.classes(if (s.panel == "queue") "tab current" else "flat").height(39).id("queue")
        bar()
        symbol("settings", "设置") {
            if (s.panel == "settings") s.changeMode(s.mode) else { s.report(""); s.panel = "settings" }
        }.size(38).id("settings")
    }.height(74).padding(horizontal=24).fillWidth().background(Color.white).fixed()
    rule()
}

private fun UiScope.footer(s: Studio) {
    rule()
    HStack(12) {
        HStack(8) {
            Circle().size(8).fill(if (s.version.isEmpty()) Color("#ecac40") else green)
            Text(if (s.version.isEmpty()) "检查 FFmpeg" else "FFmpeg  ${s.version}").fontSize(13).foregroundColor(bodyColor)
        }.fixed().onTapGesture { s.panel = "settings" }.css("cursor:pointer")
        bar()
        if (s.panel == "") {
            action("terminal", "命令预览", "bare") { s.preview() }.id("preview")
        } else {
            action("arrow-left", "返回编辑", "bare") { s.changeMode(s.mode) }.id("back")
        }
        if (s.message.isNotEmpty() || s.notice.isNotEmpty()) {
            val text = s.message.ifEmpty { s.notice }
            Text(text.shorten(42)).fontSize(13).foregroundColor(if (s.message.isEmpty()) green else warning)
                .oneLine().expanded().tooltip(text)
        } else Spacer()
        if (s.panel == "") {
            action("list-plus", "加入队列", "", 18) { s.enqueue(false) }.height(44).width(128).id("add-job")
            action("play", s.mode.start, "primary", 18) { s.enqueue(true) }
                .height(44).width(150).fontSize(15).id("start")
        } else if (s.panel == "queue") {
            if (s.active != null) {
                action("square", "取消当前", "") { s.active?.let { s.cancel(it) } }.height(42).id("cancel")
                if (s.waiting > 0 || !s.auto) {
                    if (s.auto) action("pause", "完成本项后暂停", "soft") { s.auto = false }.height(42)
                    else action("play", "继续队列", "primary") { s.runQueue() }.height(42)
                }
            } else {
                action("play", "启动队列", "primary") { s.runQueue() }.height(44).width(148)
                    .disabled { s.waiting == 0 }.id("run-queue")
            }
        }
    }.background(Color.white).height(76).padding(horizontal=26).fillWidth().fixed()
}

fun main(args: Array<String>) {
    AppTheme.Use(AppTheme.None)
    when (args.firstOrNull()) {
        "--test" -> testMedia(args[1], args[2], args.getOrNull(3))
        "--icon" -> headless(ui {
            VStack { brand(894) }.size(1024).center().cornerRadius(227).background(Color("#fff0eb"))
        }, Size(1024f,1024f), css) { host, _ -> saveFrame(host, args[1]) }
        "--frames" -> testScreens(args)
        else -> {
            val studio = Studio()
            try {
                var smokeStarted = false
                check(application {
                    name = appName
                    renderer(Renderer.Software)
                    styleSheet(css)
                    onHostCreated { host ->
                        studio.attach(host)
                        val paths = args.filter { f -> Tools.Exists(f) }.map { f -> Tools.FullPath(f) }
                        if (paths.isNotEmpty()) studio.add(paths)
                        if (args.firstOrNull() == "--smoke-window") {
                            host.FrameCompleted.subscribe { frame ->
                                if (!smokeStarted && frame.LastFrame.Rendered) {
                                    smokeStarted = true
                                    host.Dispatcher?.Post {
                                        println("PASS desktop " + host.Platform.PlatformName + " / " + host.BackendName +
                                            " / picker=" + host.Platform.Files.IsSupported + " / " + host.TopLevel?.Title)
                                        host.Window.Close()
                                    }
                                }
                            }
                        }
                    }
                    window {
                        options { StartupLocation = AwAUI.Platform.WindowStartupLocation.CenterScreen }
                        size(windowWidth, windowHeight)
                        minSize(1040, 700)
                        content { Home(studio) }
                    }
                } == 0)
            } finally { studio.close() }
        }
    }
}
