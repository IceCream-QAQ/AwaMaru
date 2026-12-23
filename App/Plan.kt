// SPDX-License-Identifier: GPL-3.0-or-later

package maru

import Maru.Media.MediaInfo
import Maru.Media.Tools
import awaui.kotlin.*

enum class Mode(val label: String, val glyph: String, val start: String, val suffix: String) {
    Video("视频压制", "video", "开始压制", "_压制"),
    Audio("音频转换", "audio-lines", "开始转换", "_音频"),
    Subtitle("字幕处理", "captions", "处理字幕", "_字幕"),
    Mux("封装合并", "layers", "开始封装", "_封装"),
    Extract("轨道抽取", "scissors", "开始抽取", "_抽取")
}

class Options {
    var container by state("mp4")
    var codec by state("H.264")
    var crf by state(22)
    var speed by state("medium")
    var height by state(0)
    var fps by state(0)
    var sound by state("aac")
    var rateMode by state(false)
    var videoRate by state("3500")
    var audioCodec by state("mp3")
    var bitrate by state(192)
    var sampleRate by state(0)
    var channels by state(0)
    var normalize by state(false)
    var track by state(0)
    var burn by state(true)
    var caption by state("")
    var externalAudio by state("")
    var muxMode by state(0)
    var keepSubs by state(true)
    var stream by state("a")
    var textType by state("srt")
    var audioType by state("mka")

    fun preset(which: Int) {
        crf = listOf(18, 22, 27)[which]
        codec = if (which == 2) "H.265" else "H.264"
        height = if (which == 2) 720 else 0
        speed = listOf("slow", "medium", "fast")[which]
        sound = "aac"
        fps = 0
        rateMode = false
        container = "mp4"
    }
    fun selected(): Int {
        if (rateMode || sound != "aac" || fps != 0 || container != "mp4") return -1
        if (codec == "H.265" && crf == 27 && height == 720 && speed == "fast") return 2
        if (codec == "H.264" && height == 0) {
            if (crf == 18 && speed == "slow") return 0
            if (crf == 22 && speed == "medium") return 1
        }
        return -1
    }
}

class Plan(
    val mode: Mode, val file: MediaInfo, val args: List<String>, val folder: String,
    val ext: String, val description: String, val overlay: String
) {
    fun target(occupied: List<String>): String {
        var n = 0
        while (true) {
            val dest = Tools.Output(file.Path, folder, mode.suffix, ext, n++)
            if (!Tools.Exists(dest) && !Tools.IsFolder(dest) && occupied.none { it.equals(dest, true) }) return dest
        }
    }
    fun command(tools: Tools, dest: String): String = tools.Describe(args.toTypedArray(), dest)
}

private fun MutableList<String>.input(path: String) {
    addAll(listOf("-protocol_whitelist", "file,pipe", "-i", path))
}

private fun Options.captionPath(file: MediaInfo): String {
    if (caption.isNotBlank()) {
        require(Tools.Exists(caption)) { "指定的字幕文件不存在" }
        require(Tools.Ext(caption) in listOf("ass", "ssa", "srt", "vtt")) { "请选择 SRT、ASS、SSA 或 VTT 字幕" }
        return caption
    }
    for (ext in listOf("ass", "srt", "ssa", "vtt", "ASS", "SRT", "SSA", "VTT")) {
        val path = Tools.Companion(file.Path, ext)
        if (Tools.Exists(path)) return path
    }
    error("未找到同名字幕，请选择字幕文件")
}

private fun Options.videoArgs(args: MutableList<String>, overlay: String) {
    val filters = mutableListOf<String>()
    if (height > 0) filters.add("scale=-2:trunc(min(ih\\,$height)/2)*2")
    // H.264 and HEVC in yuv420p require even dimensions, including for odd-sized sources.
    filters.add("pad=ceil(iw/2)*2:ceil(ih/2)*2")
    if (fps != 0) filters.add("fps=$fps")
    if (overlay.isNotEmpty()) filters.add("subtitles=filename=overlay.${Tools.Ext(overlay)}")
    args.addAll(listOf("-vf", filters.joinToString(","), "-c:v", if (codec == "H.264") "libx264" else "libx265",
        "-pix_fmt", "yuv420p", "-preset", speed))
    if (rateMode) {
        val kb = videoRate.toIntOrNull() ?: 0
        require(kb in 50..500000) { "视频码率需在 50 到 500000 kbps 之间" }
        args.addAll(listOf("-b:v", "${kb}k"))
    } else args.addAll(listOf("-crf", crf.toString()))
    if (codec == "H.265") {
        args.addAll(listOf("-x265-params", "log-level=error"))
        if (container == "mp4") args.addAll(listOf("-tag:v", "hvc1"))
    }
    if (sound != "off") {
        args.addAll(listOf("-map", "0:a?", "-c:a", sound))
        if (sound == "aac") args.addAll(listOf("-b:a", "192k"))
    } else args.add("-an")
}

fun Options.plan(mode: Mode, file: MediaInfo, folder: String): Plan {
    require(Tools.Exists(file.Path)) { "找不到源文件，请重新添加" }
    require(folder.isEmpty() || Tools.IsFolder(folder)) { "输出目录不存在，请重新选择" }
    if (mode == Mode.Video || mode == Mode.Subtitle || mode == Mode.Mux)
        require(file.Video.isNotEmpty()) { "此操作需要视频文件" }
    val args = mutableListOf("-hide_banner", "-loglevel", "warning", "-nostdin", "-n",
        "-progress", "pipe:1", "-nostats")
    args.input(file.Path)
    var overlay = ""
    var ext = container
    val desc: String
    when (mode) {
        Mode.Video -> {
            args.addAll(listOf("-map", "0:V:0"))
            videoArgs(args, "")
            val quality = if (rateMode) "$videoRate kbps" else "CRF $crf"
            desc = "$codec  ·  $quality"
        }
        Mode.Audio -> {
            require(file.Count("a") > track) { "没有第 ${track + 1} 条音轨" }
            ext = if (audioCodec == "aac") "m4a" else audioCodec
            val encoder = when (audioCodec) {
                "mp3" -> "libmp3lame"
                "wav" -> "pcm_s16le"
                "opus" -> "libopus"
                else -> audioCodec
            }
            args.addAll(listOf("-map", "0:a:$track", "-vn", "-c:a", encoder))
            val lossy = audioCodec in listOf("mp3", "aac", "opus")
            if (lossy) args.addAll(listOf("-b:a", "${bitrate}k"))
            if (audioCodec == "opus") args.addAll(listOf("-ar", "48000"))
            else if (sampleRate > 0) args.addAll(listOf("-ar", sampleRate.toString()))
            if (channels > 0) args.addAll(listOf("-ac", channels.toString()))
            if (normalize) args.addAll(listOf("-af", "loudnorm=I=-16:TP=-1.5:LRA=11"))
            desc = "音轨 ${track+1}" + if (lossy) "  ·  $bitrate kbps" else "  ·  无损编码"
        }
        Mode.Subtitle -> {
            val captionFile = captionPath(file)
            if (burn) {
                overlay = captionFile
                args.addAll(listOf("-map", "0:V:0"))
                videoArgs(args, overlay)
                desc = "烧录字幕  ·  $codec"
            } else {
                args.input(captionFile)
                args.addAll(listOf("-map", "0:V:0", "-map", "0:a?", "-map", "1:s:0",
                    "-c", "copy", "-c:s", if (ext == "mp4") "mov_text" else if (Tools.Ext(captionFile) == "vtt") "srt" else "copy",
                    "-disposition:s:0", "default"))
                desc = "软字幕  ·  音视频直拷"
            }
        }
        Mode.Mux -> {
            if (muxMode != 0) {
                require(Tools.Exists(externalAudio)) { "请先选择外部音频" }
                args.input(externalAudio)
            }
            args.addAll(listOf("-map", "0:V"))
            if (muxMode != 1) args.addAll(listOf("-map", "0:a?"))
            if (muxMode != 0) args.addAll(listOf("-map", "1:a:0"))
            args.addAll(listOf("-c", "copy"))
            if (keepSubs && file.Count("s") > 0) {
                args.addAll(listOf("-map", "0:s?"))
                if (ext == "mp4") args.addAll(listOf("-c:s", "mov_text"))
                else args.addAll(listOf("-map", "0:t?"))
            }
            desc = listOf("重新封装", "替换音频", "追加音轨")[muxMode] + "  ·  直拷"
        }
        Mode.Extract -> {
            val kind = if (stream == "v") "V" else stream
            require(file.Count(stream) > track) { "找不到所选的第 ${track + 1} 条轨道" }
            args.addAll(listOf("-map", "0:$kind:$track"))
            ext = when (stream) { "a" -> audioType; "s" -> textType; else -> "mkv" }
            val encoder = when (ext) { "srt" -> "srt"; "ass" -> "ass"; else -> "copy" }
            args.addAll(listOf("-c", encoder))
            if (ext == "mks" || ext == "mka") args.addAll(listOf("-f", "matroska"))
            val label = when (stream) { "a" -> "音频"; "s" -> "字幕"; else -> "视频" }
            desc = "$label ${track + 1}  ·  ${file.Track(stream, track).uppercase()}"
        }
    }
    if (ext == "mp4" || ext == "m4a") args.addAll(listOf("-movflags", "+faststart"))
    return Plan(mode, file, args.toList(), folder, ext, desc, overlay)
}
