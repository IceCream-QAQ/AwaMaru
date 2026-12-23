// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import awaui.kotlin.*
import Maru.Media.Tools

fun UiScope.sourceColumn(s: Studio) {
    VStack(16) {
        VStack(15) {
            HStack(9) {
                title("files", "输入文件")
                countBadge(s.files.size)
                Spacer()
                if (s.files.isNotEmpty()) {
                    action("trash-2", "清空") { s.clearFiles() }.id("clear-files")
                    action("plus", "添加文件", "soft") { s.pickFiles() }.id("pick")
                } else {
                    Text("支持批量处理").fontSize(13).foregroundColor(muted)
                }
            }.height(32).fixed()
            if (s.files.isEmpty()) {
                VStack(if (s.compact) 8 else 11) {
                    mascot(s.compact)
                    Text(if (s.mode == Mode.Audio) "拖入音频或视频文件" else "将媒体文件拖放到这里")
                        .fontSize(19).bold().css(if (s.compact) "margin-top:0" else "margin-top:5px")
                    note(if (s.mode == Mode.Audio) "MP3、WAV、FLAC、M4A、MP4 等格式" else "支持 MP4、MKV、MOV、AVI 等格式")
                    action("plus", "添加文件", "primary", 18) { s.pickFiles() }.id("pick")
                        .width(134).height(42).fontSize(15).css("margin-top:10px")
                }.expanded().classes("drop").center().fillWidth().css("padding-bottom:6px;min-height:0")
            } else {
                ScrollView(spacing=9) {
                    ForEach(s.files, key = { it.path }) { item ->
                        val f = item.media
                        val picked = s.selected === item
                        HStack(12) {
                            if (f != null && f.Thumb.isNotEmpty()) {
                                Image(f.Thumb).width(84).height(48).cornerRadius(6).fixed()
                            } else {
                                VStack { glyph(if (item.error.isEmpty()) "audio-lines" else "triangle-alert", 23) }
                                    .center().foregroundColor(accent).width(84).height(48).background(pale).cornerRadius(6).fixed()
                            }
                            VStack(6) {
                                Text(Tools.Name(item.path).shorten(28)).bold().oneLine().tooltip(item.path)
                                val line = when {
                                    item.error.isNotEmpty() -> item.error.shorten(33)
                                    f == null -> "正在分析媒体…"
                                    f.Video.isEmpty() -> "${f.Audio}   ·   ${f.Duration}   ·   ${f.Size}"
                                    else -> "${f.Dimensions}   ·   ${f.Duration}   ·   ${f.Size}"
                                }
                                Text(line).oneLine().fontSize(12).foregroundColor(if (item.error.isEmpty()) muted else warning)
                            }.expanded().classes("area")
                            symbol("x", "移除文件") { s.remove(item) }.id("remove-${s.files.indexOf(item)}")
                        }.height(76).padding(horizontal=12).classes(if (picked) "file focused" else "file")
                            .fixed().onTapGesture { if (s.files.contains(item)) s.selected = item }
                            .onDoubleClick { if (s.files.contains(item)) { s.selected = item; s.panel = "info" } }
                    }
                }.expanded().classes("area").id("file-list")
                val selected = s.selected?.media
                if (selected != null) {
                    rule()
                    HStack(8) {
                        val summary = listOf(selected.Video, selected.Fps, selected.Audio,
                            if (selected.Count("a") > 1) "${selected.Count("a")} 条音轨" else "")
                            .filter { it.isNotBlank() }.joinToString("  ·  ")
                        Text(summary).foregroundColor(muted).fontSize(13).oneLine().expanded()
                        action("info", "媒体信息") { s.panel = "info" }.id("details")
                    }.height(26).fixed()
                }
            }
        }.card().padding(22).expanded().fillWidth().id("drop-zone")
            .onDrop({ it.Files.Count > 0 || it.Uris.Count > 0 }) { s.drop(it.Data) }
        VStack(13) {
            HStack(9) {
                title("folder-open", "输出目录")
                Spacer()
                if (s.output.isNotEmpty()) action("undo-2", "同源目录") { s.configureOutput("") }.height(26)
            }.height(26)
            HStack(10) {
                HStack(10) {
                    glyph("folder", 16).foregroundColor(muted)
                    Text(if (s.output.isEmpty()) "与源文件相同" else s.output.shorten(35))
                        .foregroundColor(bodyColor).oneLine().expanded()
                }.expanded().height(39).background(paper).cornerRadius(9).padding(horizontal=13)
                    .classes("area").tooltip(s.output.ifEmpty { "输出到每个源文件所在的文件夹" })
                Button("浏览…") { s.pickFolder(false) }.height(39).width(84).id("output")
            }
        }.card().padding(horizontal=22,vertical=18).fillWidth().fixed()
    }.expanded().fillHeight().classes("area")
}
