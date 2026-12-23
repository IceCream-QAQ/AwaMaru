// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import AwAUI.UI.Element
import Maru.Media.Tools
import awaui.kotlin.*
import kotlin.math.roundToInt

fun UiScope.inspector(s: Studio) {
    val title = when (s.mode) {
        Mode.Video -> "压制设置"
        Mode.Audio -> "音频设置"
        Mode.Subtitle -> "字幕设置"
        Mode.Mux -> "封装设置"
        Mode.Extract -> "抽取设置"
    }
    VStack(17) {
        HStack(9) {
            title("sliders-horizontal", title)
            Spacer()
            action("rotate-ccw", "恢复默认", "bare", 14) { s.reset() }.height(30).id("reset")
        }.height(32).fixed()
        ScrollView(spacing=if (s.compact) 10 else 15) {
            val opt = s.options
            when (s.mode) {
                Mode.Video -> videoForm(opt)
                Mode.Audio -> audioForm(s, opt)
                Mode.Subtitle -> subtitleForm(s, opt)
                Mode.Mux -> muxForm(s, opt)
                Mode.Extract -> extractForm(s, opt)
            }
        }.expanded().classes("area").key(s.mode.name).id("form")
    }.card().width(484).padding(22).fillHeight().fixed()
}

private fun UiScope.line(label: String, content: UiScope.() -> Unit) =
    HStack(12) {
        caption(label).width(85).fixed()
        content()
    }.fixed().fillWidth()

private fun UiScope.pick(
    key: String, values: List<String>, selected: Int, set: (Int) -> Unit
) {
    HStack(2) {
        for (i in values.indices) {
            Button(values[i]) { set(i) }.classes(if (selected == i) "pick chosen" else "pick")
                .height(32).expanded().id("$key-$i")
        }
    }.background(paper).cornerRadius(10).padding(3).height(38).expanded().classes("area")
}

private fun UiScope.container(o: Options) {
    line("封装格式") {
        pick("container", listOf("MP4","MKV"), if (o.container == "mp4") 0 else 1) {
            o.container = if (it == 0) "mp4" else "mkv"
        }
    }
}

private fun UiScope.videoForm(o: Options) {
    HStack(10) {
        val names = listOf("高画质", "日常均衡", "小体积")
        val icons = listOf("gem", "scale", "package")
        val explain = listOf("H.264 · CRF 18 · 慢速", "H.264 · CRF 22 · 中速", "H.265 · CRF 27 · 最高 720p")
        for (i in names.indices) {
            val chosen = i == o.selected()
            Button(action = { o.preset(i) }) {
                HStack(8) {
                    glyph(icons[i], 18).foregroundColor(if (chosen) accent else bodyColor)
                    Text(names[i])
                }.center()
            }.height(50).expanded().classes(if (chosen) "preset marked" else "preset")
                .id("preset-$i").tooltip(explain[i])
        }
    }.height(50).fixed()
    rule()
    container(o)
    videoSettings(o, true)
}

private fun adjust(o: Options, element: Element?, x: Float) {
    val rect = element?.BoundingRect ?: return
    val ratio = ((x - rect.Left - 9f) / (rect.Width - 18f)).coerceIn(0f, 1f)
    o.crf = (ratio * 51f).roundToInt()
}

private fun UiScope.quality(o: Options) {
    HStack(12) {
        action("arrow-left-right", if (o.rateMode) "码率" else "质量 CRF", "bare", 13) {
            o.rateMode = !o.rateMode
        }.width(85).css("padding:0;justify-content:flex-start;color:#4c4e62")
            .id("rate-mode").tooltip("切换恒定质量或平均码率")
        if (o.rateMode) {
            TextField("视频码率", o.videoRate) { o.videoRate = it }.expanded().id("bitrate")
            note("kbps")
        } else {
            val current = o.crf
            Canvas(version = current) {
                val cy = height / 2f
                val mark = 9f + (width - 18f) * current / 51f
                line(9f, cy, width-9f, cy, Color("#e8e9f0"), 5f)
                line(9f, cy, mark, cy, accent, 5f)
                circle(9f, cy, 2.5f, accent)
                circle(width-9f, cy, 2.5f, Color("#e8e9f0"))
                circle(mark, cy, 8f, accent)
                circle(mark, cy, 4.3f, Color.white)
            }.expanded().height(34).css("cursor:pointer").id("crf")
                .configureElement { el -> el.OnPointerDown = { e -> adjust(o, e.CurrentTarget, e.Position.X) } }
                .onDrag { adjust(o, it.CurrentTarget, it.Position.X) }
                .tooltip("数值越小，画质越高，文件通常越大")
            HStack(1) {
                Button("−") { o.crf = maxOf(0, o.crf - 1) }.classes("bare").width(27).height(31).id("less")
                Text(current.toString()).bold().width(27).css("text-align:center")
                Button("+") { o.crf = minOf(51, o.crf + 1) }.classes("bare").width(27).height(31).id("more")
            }.border(edge).cornerRadius(9).height(36).padding(horizontal=2)
        }
    }.height(38).fixed()
}

private fun UiScope.videoSettings(o: Options, all: Boolean) {
    line("视频编码") {
        val codecs = listOf("H.264", "H.265")
        pick("codec", codecs, codecs.indexOf(o.codec)) { o.codec = codecs[it] }
    }
    quality(o)
    line("编码速度") {
        val speeds = listOf("veryfast","fast","medium","slow","veryslow")
        pick("speed", listOf("极快","快速","中速","慢速","极慢"), speeds.indexOf(o.speed)) { o.speed = speeds[it] }
    }
    if (all) {
        line("分辨率") {
            val sizes = listOf(0, 2160, 1080, 720, 480)
            pick("resolution", listOf("原始","4K","1080p","720p","480p"), sizes.indexOf(o.height)) { o.height = sizes[it] }
        }.tooltip("保持画面比例，限制最大高度，不放大小分辨率视频")
        line("帧率") {
            val rates = listOf(0, 24, 25, 30, 50, 60)
            pick("fps", listOf("原始","24","25","30","50","60"), rates.indexOf(o.fps)) { o.fps = rates[it] }
        }
        rule()
    }
    line("音频处理") {
        val options = listOf("aac","copy","off")
        pick("sound", listOf("AAC 192k","直接复制","移除音频"), options.indexOf(o.sound)) { o.sound = options[it] }
    }
}

private fun UiScope.trackLine(s: Studio, o: Options) {
    val f = s.selected?.media
    val n = f?.Count(o.stream) ?: 0
    val codec = f?.Track(o.stream, o.track)?.uppercase().orEmpty()
    line("轨道序号") {
        Button("−") { o.track = maxOf(0, o.track - 1) }.width(40).id("prev-track").disabled { o.track == 0 }
        Text("第 ${o.track + 1} 轨   $codec").css("text-align:center").expanded()
        Button("+") { o.track++ }.width(40).id("next-track").disabled { o.track >= maxOf(0, n-1) }
    }
    if (f != null && (n == 0 || o.track >= n)) {
        Text("选中文件没有这条轨道，请检查媒体信息").fontSize(13).foregroundColor(warning).fixed()
    }
}

private fun UiScope.audioForm(s: Studio, o: Options) {
    trackLine(s, o)
    rule()
    line("输出格式") {
        val formats = listOf("mp3", "aac", "flac", "wav", "opus")
        pick("audio", listOf("MP3","AAC","FLAC","WAV","Opus"), formats.indexOf(o.audioCodec)) { o.audioCodec = formats[it] }
    }
    if (o.audioCodec !in listOf("wav", "flac")) {
        line("码率 kbps") {
            val rates = listOf(96, 128, 192, 256, 320)
            pick("kbps", rates.map { it.toString() }, rates.indexOf(o.bitrate)) { o.bitrate = rates[it] }
        }
    }
    if (o.audioCodec != "opus") {
        line("采样率") {
            val rates = listOf(0, 44100, 48000)
            pick("hz", listOf("原始","44.1 kHz","48 kHz"), rates.indexOf(o.sampleRate)) { o.sampleRate = rates[it] }
        }
    }
    line("声道") { pick("channels", listOf("原始","单声道","立体声"), o.channels) { o.channels = it } }
    line("响度标准化") {
        pick("loudness", listOf("关闭","−16 LUFS"), if (o.normalize) 1 else 0) { o.normalize = it == 1 }
    }
    hint("可直接从视频中转出音频。批量转换会对每个文件使用相同的轨道序号。AAC 保存为 M4A 文件。")
}

private fun UiScope.hint(text: String) {
    HStack(10) {
        glyph("info", 16).foregroundColor(muted)
        Text(text).fontSize(13).foregroundColor(bodyColor).expanded().css("line-height:21px")
    }.padding(14).background(paper).cornerRadius(10).fixed()
}

private fun UiScope.extraPath(label: String, path: String, placeholder: String, choose: () -> Unit, clear: () -> Unit) {
    line(label) {
        action("folder-open", if (path.isEmpty()) placeholder else Tools.Name(path).shorten(23), "")
            { choose() }.expanded().id("extra")
        if (path.isNotEmpty()) symbol("x", "清除选择", clear)
    }
}

private fun UiScope.subtitleForm(s: Studio, o: Options) {
    line("处理方式") {
        pick("caption-mode", listOf("烧录到画面","封装软字幕"), if (o.burn) 0 else 1) { o.burn = it == 0 }
    }
    extraPath("字幕文件", o.caption, "自动匹配同名字幕", { s.pickExtra(true) }, { o.caption = "" })
    hint(if (o.caption.isEmpty()) "在源文件旁查找同名 ASS、SRT、SSA 或 VTT 字幕。也可以单独指定一份字幕。"
        else "已指定的字幕会用于本批次的全部输入文件。")
    rule()
    container(o)
    if (o.burn) videoSettings(o, false)
    else hint(if (o.container == "mp4") "音视频直接复制，字幕转换为可开关的 MP4 文本轨道。复杂排版可能丢失。"
        else "保留原视频和音轨，添加指定的字幕。MKV 支持保留 ASS 字幕样式。")
}

private fun UiScope.muxForm(s: Studio, o: Options) {
    container(o)
    line("音轨操作") {
        pick("mux", listOf("保留原音","替换音频","追加音轨"), o.muxMode) { o.muxMode = it }
    }
    if (o.muxMode != 0)
        extraPath("外部音频", o.externalAudio, "选择音频文件", { s.pickExtra(false) }, { o.externalAudio = "" })
    line("内置字幕") {
        pick("keep-subtitle", listOf("保留","移除"), if (o.keepSubs) 0 else 1) { o.keepSubs = it == 0 }
    }
    rule()
    hint("直接复制视频与音频，不重新压制。外部音频取第一条音轨。MP4 要求轨道兼容，含有图片字幕的文件建议封装为 MKV。")
}

private fun UiScope.extractForm(s: Studio, o: Options) {
    val types = listOf("a","v","s")
    line("轨道类型") {
        pick("stream", listOf("音频","视频","字幕"), types.indexOf(o.stream)) { o.stream = types[it]; o.track = 0 }
    }
    trackLine(s, o)
    rule()
    when (o.stream) {
        "s" -> line("输出格式") {
            val exts = listOf("srt","ass","mks")
            pick("sub-ext", listOf("SRT","ASS","原轨 MKS"), exts.indexOf(o.textType)) { o.textType = exts[it] }
        }
        "a" -> line("输出格式") {
            pick("audio-ext", listOf("MKA","M4A"), if (o.audioType == "mka") 0 else 1) { o.audioType = if (it == 0) "mka" else "m4a" }
        }
        else -> line("输出格式") { caption("MKV   ·   仅视频轨道") }
    }
    hint(when (o.stream) {
        "s" -> "文本字幕可转换为 SRT 或 ASS。图片字幕请选择 MKS 保留原轨道。"
        "a" -> "直接复制指定音轨。MKA 兼容多种编码，AAC 音轨也可保存为 M4A。"
        else -> "只复制选定的视频轨道，不包含音频和字幕。"
    })
}
