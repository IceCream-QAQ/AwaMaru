// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import Maru.Media.Tools
import awaui.kotlin.*

fun UiScope.settingsScreen(s: Studio) {
    HStack(18) {
        VStack(19) {
            HStack(9) { title("settings", "应用设置") }
            rule()
            HStack {
                Text("媒体工具目录").bold().fontSize(16)
                Spacer()
                action("refresh-cw", "自动查找") { s.checkTools(Tools(""), true) }.id("detect")
            }
            note("选择同时包含 ffmpeg 和 ffprobe 的文件夹。可使用安装包自带的版本，也可以换成本机的其他版本。")
            HStack(10) {
                Text(s.tools.DirectoryPath.ifEmpty { "未找到工具目录" }.shorten(43)).oneLine().expanded()
                    .foregroundColor(bodyColor).tooltip(s.tools.DirectoryPath)
                Button("更改目录") { s.pickFolder(true) }.id("engine-dir")
            }.padding(12).background(paper).cornerRadius(10)
            HStack(9) {
                Circle().size(8).fill(if (s.version.isNotEmpty()) green else accent)
                caption(if (s.version.isNotEmpty()) "FFmpeg ${s.version} 和 ffprobe 已就绪" else "需要配置媒体工具")
            }
            rule()
            Text("文件输出").bold().fontSize(16)
            note("默认在源文件旁保存成片。可在编辑页为所有任务选择其他目录。遇到同名文件会自动添加序号。")
            note("关闭窗口会取消尚未完成的任务，并清空本次队列。")
        }.card().padding(26).expanded().fillHeight()
        VStack(12) {
            brand(102)
            Text(appName).fontSize(25).bold()
            note("版本 0.1.0")
            VStack {}.height(12)
            caption("Kotlin  ·  DotKt  ·  kAwA")
            note("音视频处理在本机完成")
            VStack {}.height(8)
            caption("内置 FFmpeg 及 ffprobe")
            note("GNU GPL 第 3 版或更新版本 · 不提供担保")
            if (Tools.Exists(Tools.SourceNotice)) {
                action("folder-open", "定位许可和对应源码说明", "soft") {
                    s.reveal(Tools.SourceNotice)
                }.id("source-notice")
            } else {
                action("copy", "复制 FFmpeg 源码说明链接", "soft") {
                    s.copy("https://github.com/IceCream-QAQ/AwaMaru/blob/master/docs/ffmpeg-sources.md")
                }.id("source-notice")
            }
        }.center().width(370).fillHeight().card()
    }.padding(22).expanded().fillWidth().classes("area")
}

private fun UiScope.codeBlock(text: String) {
    ScrollView {
        SelectableText(text).fontSize(13).foregroundColor(Color("#f3f1fa"))
            .css("white-space:pre-wrap;overflow-wrap:anywhere;word-break:break-all;line-height:22px").fillWidth()
    }.background(Color("#29293c")).cornerRadius(11).padding(16).expanded().fillWidth().classes("area")
}

fun UiScope.detailsScreen(s: Studio) {
    val commands = s.panel == "command"
    val current = s.selected?.media
    VStack {
        VStack(16) {
            HStack(9) {
                title(if (commands) "terminal" else "file-search", if (commands) "命令预览" else "媒体信息")
                Spacer()
                symbol("x", "关闭") { s.changeMode(s.mode) }.id("close-details")
            }
            if (commands) {
                caption(s.commandHint)
                codeBlock(s.command)
                HStack(12) {
                    note("显示所选文件的导出命令，实际执行时先写入临时文件。").expanded()
                    action("copy", "复制命令", "soft") { s.copy(s.command) }.id("copy")
                }
            } else if (current != null) {
                HStack(20) {
                    if (current.Thumb.isNotEmpty()) Image(current.Thumb).width(208).height(117).cornerRadius(9)
                    VStack(10) {
                        Text(current.Name.shorten(55)).fontSize(17).bold().oneLine()
                        caption(listOf(current.Size, current.Duration, current.Fps).filter { it.isNotEmpty() }.joinToString("   ·   "))
                        note(current.Path.shorten(72)).oneLine().tooltip(current.Path)
                    }.expanded()
                }.fixed()
                rule()
                Text("轨道列表").bold().fontSize(16)
                ScrollView(10) {
                    for (line in current.Details.split('\n')) {
                        SelectableText(line).fontSize(14).foregroundColor(bodyColor)
                            .padding(14).cornerRadius(9).background(paper).fixed()
                    }
                }.expanded().classes("area")
                HStack(10) {
                    Spacer()
                    action("copy", "复制信息", "soft") { s.copy(current.Path + "\n" + current.Details) }
                    action("folder-open", "定位源文件", "") { s.reveal(current.Path) }
                }
            }
        }.padding(26).card().expanded().fillWidth()
    }.padding(22).expanded().fillWidth().classes("area")
}

private fun Job.tint() = when (status) {
    "done" -> green
    "running", "stopping" -> accentInk
    "failed" -> warning
    else -> muted
}

fun UiScope.queueScreen(s: Studio) {
    HStack(18) {
        VStack(15) {
            HStack(9) {
                title("list-video", "任务队列")
                countBadge(s.queue.size)
                Spacer()
                if (s.queue.any { it.status in listOf("failed", "cancelled", "done") })
                    action("trash-2", "清理已结束") { s.clearFinished() }.id("cleanup")
            }.height(32).fixed()
            if (s.queue.isEmpty()) {
                VStack(12) {
                    mascot()
                    Text("队列为空").fontSize(18).bold()
                    note("添加文件并选择参数，即可创建任务")
                    action("arrow-left", "返回编辑", "soft") { s.changeMode(s.mode) }.height(40)
                }.center().expanded().fillWidth()
            } else {
                ScrollView(10) {
                    ForEach(s.queue, key = { it.number }) { job ->
                        val running = job === s.active
                        VStack(10) {
                            HStack(11) {
                                VStack { glyph(job.plan.mode.glyph, 20).foregroundColor(accentInk) }
                                    .size(42).background(pale).cornerRadius(10).center().fixed()
                                VStack(5) {
                                    Text(Tools.Name(job.target).shorten(27)).bold().oneLine()
                                    Text("${job.plan.mode.label}   ·   ${job.plan.description}").fontSize(12)
                                        .oneLine().foregroundColor(muted)
                                }.expanded().classes("area")
                                Text(job.stateName).fontSize(13).bold().foregroundColor(job.tint())
                                when (job.status) {
                                    "done" -> symbol("folder-open", "定位输出文件") { s.reveal(job.target) }
                                    "cancelled", "failed" -> symbol("rotate-ccw", "重试") { s.retry(job) }
                                    else -> symbol("x", "取消任务") { s.cancel(job) }
                                }
                            }
                            if (running) {
                                VStack {
                                    VStack {}.height(5).css("width:${job.percent}%").background(accent).cornerRadius(3)
                                }.height(5).background(edge).cornerRadius(3).fillWidth()
                            }
                        }.padding(14).classes(if (job === s.focus) "file focused" else "file")
                            .fixed().onTapGesture { if (s.queue.contains(job)) s.focus = job }.id("job-${job.number}")
                    }
                }.expanded().classes("area")
                rule()
                HStack(10) {
                    val completed = s.queue.count { it.status == "done" }
                    note("已完成 $completed    ·    等待 ${s.waiting}    ·    失败 ${s.queue.count { it.status == "failed" }}")
                    Spacer()
                    note(if (s.active != null && !s.auto) "当前任务结束后暂停" else "逐项执行")
                }
            }
        }.padding(22).card().expanded().fillHeight()
        val job = s.focus
        if (job != null) {
            VStack(14) {
                HStack(9) {
                    title("clipboard-list", "任务详情")
                    Spacer()
                    Text(job.stateName).bold().foregroundColor(job.tint())
                }.height(32)
                rule()
                Text(job.plan.file.Name.shorten(34)).fontSize(16).bold().oneLine()
                caption("${job.plan.description}   ·   ${job.plan.ext.uppercase()}")
                note(job.target.shorten(55)).tooltip(job.target)
                if (job.plan.overlay.isNotEmpty()) note("字幕   " + Tools.Name(job.plan.overlay).shorten(27))
                when (job.status) {
                    "done" -> action("folder-open", "定位输出文件   ·   ${Tools.SizeOf(job.target)}", "soft") { s.reveal(job.target) }
                    "failed" -> Text(Tools.ErrorText(job.log).shorten(60)).fontSize(13).foregroundColor(warning)
                    "running" -> caption("${job.percent}%   ·   ${job.speed.ifBlank { "处理中" }}")
                    "cancelled" -> note("已取消，未保留半成品")
                    else -> note("等待执行")
                }
                HStack {
                    Text("命令与日志").bold()
                    Spacer()
                    action("copy", "复制命令") { s.copy(job.command) }
                    if (job.log.isNotBlank()) action("copy", "复制日志") { s.copy(job.log) }
                }
                val text = if (job.log.isEmpty()) job.command else job.log + "\n\n" + job.command
                codeBlock(text)
            }.padding(22).width(452).card().fillHeight().fixed()
        }
    }.padding(22).expanded().fillWidth().classes("area")
}
