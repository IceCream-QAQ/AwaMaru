// SPDX-License-Identifier: GPL-3.0-or-later

using System.Globalization;
using System.Text.Json;

namespace Maru.Media;

public sealed class MediaInfo
{
    public string Path { get; }
    public string Name => Tools.Name(Path);
    public string Size => Tools.SizeOf(Path);
    public string Thumb { get; internal set; } = "";
    public string Video { get; private set; } = "";
    public string Audio { get; private set; } = "";
    public string Dimensions { get; private set; } = "";
    public string Fps { get; private set; } = "";
    public string Details { get; private set; } = "";
    public double Seconds { get; private set; }
    public string Duration => Tools.Time(Seconds);
    readonly List<string> audio = [], video = [], subs = [];
    public int Count(string kind) => Tracks(kind).Count;
    public string Track(string kind, int i) => i < 0 || i >= Count(kind) ? "" : Tracks(kind)[i];
    List<string> Tracks(string kind) => kind == "a" ? audio : kind == "s" ? subs : video;
    static string Value(JsonElement el, string key) => el.TryGetProperty(key, out var s) ? s.ToString() : "";
    static double Number(string str) => double.TryParse(str, NumberStyles.Float, CultureInfo.InvariantCulture, out double n)
        && double.IsFinite(n) ? n : 0;

    internal MediaInfo(string path, string json)
    {
        Path = path;
        using var doc = JsonDocument.Parse(json);
        var root = doc.RootElement;
        if (root.TryGetProperty("format", out var format)) Seconds = Number(Value(format, "duration"));
        var details = new List<string>();
        foreach (var stream in root.GetProperty("streams").EnumerateArray()) {
            string codec = Value(stream, "codec_name"), type = Value(stream, "codec_type");
            string lang = stream.TryGetProperty("tags", out var tags) ? Value(tags, "language") : "";
            string label = codec.ToUpperInvariant() + (lang is "" or "und" ? "" : " · " + lang);
            if (type == "video") {
                if (stream.TryGetProperty("disposition", out var d) && Value(d, "attached_pic") == "1") continue;
                var dim = Value(stream, "width") + " × " + Value(stream, "height");
                if (video.Count == 0) {
                    Video = codec switch { "h264" => "H.264", "hevc" => "H.265", _ => codec.ToUpperInvariant() };
                    Dimensions = dim;
                    var rate = Value(stream, "avg_frame_rate").Split('/');
                    if (rate.Length == 2 && Number(rate[1]) > 0)
                        Fps = (Number(rate[0]) / Number(rate[1])).ToString("0.##", CultureInfo.InvariantCulture) + " fps";
                }
                video.Add(codec);
                details.Add($"视频 {video.Count}    {label}    {dim}");
            } else if (type == "audio") {
                if (audio.Count == 0) Audio = codec.ToUpperInvariant();
                audio.Add(codec);
                details.Add($"音频 {audio.Count}    {label}    {Value(stream,"sample_rate")} Hz    {Value(stream,"channels")} 声道");
            } else if (type == "subtitle") {
                subs.Add(codec);
                details.Add($"字幕 {subs.Count}    {label}");
            }
        }
        if (details.Count == 0) throw new IOException("没有可用的音频、视频或字幕轨道");
        Details = string.Join("\n", details);
    }
}
