// SPDX-License-Identifier: GPL-3.0-or-later

using System.Diagnostics;
using System.Text;
using System.Text.Json;
using System.Text.Json.Serialization;
using System.Globalization;

namespace Maru.Media;

// Only the process boundary, file I/O and JSON live here. The app's operations,
// arguments, queue and user interface are built in Kotlin.
public sealed class Tools
{
    public string DirectoryPath { get; }
    public string Ffmpeg { get; }
    public string Ffprobe { get; }
    public bool Ready => Path.IsPathFullyQualified(DirectoryPath) && File.Exists(Ffmpeg) && File.Exists(Ffprobe);

    public Tools(string folder)
    {
        string extension = OperatingSystem.IsWindows() ? ".exe" : "";
        var paths = new List<string> {
            Path.Combine(AppContext.BaseDirectory, "tools"), AppContext.BaseDirectory
        };
        paths.AddRange((Environment.GetEnvironmentVariable("PATH") ?? "").Split(Path.PathSeparator));
        if (!OperatingSystem.IsWindows()) paths.AddRange(["/opt/homebrew/bin", "/usr/local/bin", "/usr/bin"]);
        string Locate(string path, string exe) => Path.Combine(path, exe + extension);
        DirectoryPath = !string.IsNullOrWhiteSpace(folder) ? folder :
            paths.FirstOrDefault(p => Path.IsPathFullyQualified(p) && File.Exists(Locate(p, "ffmpeg"))
                && File.Exists(Locate(p, "ffprobe"))) ?? "";
        Ffmpeg = Locate(DirectoryPath, "ffmpeg");
        Ffprobe = Locate(DirectoryPath, "ffprobe");
    }

    public static string Name(string path) => Path.GetFileName(path);
    public static string Parent(string path) => Path.GetDirectoryName(path) ?? "";
    public static string Ext(string path) => Path.GetExtension(path).ToLowerInvariant().TrimStart('.');
    public static bool Exists(string path) => File.Exists(path);
    public static bool IsFolder(string path) => Directory.Exists(path);
    public static string FullPath(string path) => Path.GetFullPath(path);
    public static string SourceNotice => Path.GetFullPath(Path.Combine(AppContext.BaseDirectory,
        OperatingSystem.IsMacOS() ? "../Resources/licenses" : "licenses", "SOURCES.txt"));
    public static string SizeOf(string path)
    {
        try {
            double n = new FileInfo(path).Length;
            string[] units = ["B", "KB", "MB", "GB", "TB"];
            int i = 0;
            while (n >= 1024 && i < units.Length - 1) { i++; n /= 1024; }
            return n.ToString("0.#", CultureInfo.InvariantCulture) + " " + units[i];
        } catch { return "—"; }
    }

    public static string Companion(string input, string ext) => Path.ChangeExtension(input, ext);
    public static string Output(string input, string directory, string suffix, string ext, int counter)
    {
        var folder = directory.Length == 0 ? Parent(input) : directory;
        var extra = counter == 0 ? "" : $" ({counter})";
        return Path.Combine(folder, Path.GetFileNameWithoutExtension(input) + suffix + extra + "." + ext);
    }
    public static string Time(double seconds)
    {
        if (seconds <= 0 || seconds > 315360000) return "—";
        var t = TimeSpan.FromSeconds(seconds);
        return $"{(int)t.TotalHours:D2}:{t.Minutes:D2}:{t.Seconds:D2}";
    }

    static string Quote(string s)
    {
        if (s.Length > 0 && s.All(c => char.IsLetterOrDigit(c) || "_./-:=".Contains(c))) return s;
        return "'" + s.Replace("'", OperatingSystem.IsWindows() ? "''" : "'\\''") + "'";
    }
    public string Describe(string[] args, string dest) =>
        (OperatingSystem.IsWindows() ? "& " : "") + Quote(Ffmpeg) + " " +
        string.Join(" ", args.Append(dest).Select(Quote));

    internal Process Start(bool probe, IEnumerable<string> args, string? cwd = null)
    {
        if (!Ready) throw new IOException("未找到 ffmpeg 和 ffprobe，请在设置里选择工具目录");
        var options = new ProcessStartInfo(probe ? Ffprobe : Ffmpeg) {
            RedirectStandardOutput = true, RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8, StandardErrorEncoding = Encoding.UTF8,
            UseShellExecute = false, CreateNoWindow = true,
            WorkingDirectory = cwd ?? Path.GetTempPath()
        };
        foreach (var arg in args) options.ArgumentList.Add(arg);
        return Process.Start(options) ?? throw new IOException("无法启动媒体工具");
    }

    internal static void Stop(Process p)
    {
        try { if (!p.HasExited) p.Kill(entireProcessTree: true); }
        catch { try { p.Kill(); } catch { } }
    }

    internal async Task<string> Capture(bool probe, string[] args, CancellationToken token)
    {
        using var deadline = CancellationTokenSource.CreateLinkedTokenSource(token);
        deadline.CancelAfter(TimeSpan.FromSeconds(30));
        using var p = Start(probe, args);
        using var reg = deadline.Token.Register(() => Stop(p));
        Task<string> stdout = p.StandardOutput.ReadToEndAsync(), stderr = p.StandardError.ReadToEndAsync();
        await p.WaitForExitAsync();
        string result = await stdout, errors = (await stderr).Trim();
        token.ThrowIfCancellationRequested();
        if (deadline.IsCancellationRequested) throw new TimeoutException("读取超时，请检查文件");
        if (p.ExitCode != 0) throw new IOException(errors.Length == 0 ? "媒体工具返回错误 " + p.ExitCode : errors);
        return result;
    }

    public string Check()
    {
        var version = Capture(false, ["-version"], default).GetAwaiter().GetResult();
        var probe = Capture(true, ["-version"], default).GetAwaiter().GetResult();
        if (!version.StartsWith("ffmpeg version ") || !probe.StartsWith("ffprobe version "))
            throw new IOException("工具版本信息无效");
        return version.Split(' ')[2].Split('-')[0];
    }

    public static string ErrorText(string message)
    {
        string text = message.Trim();
        if (text.Contains("Invalid data found")) return "无法识别媒体格式，文件可能已损坏";
        if (text.Contains("Permission denied") || text.Contains("Access to the path")) return "没有文件读写权限，请更换输出目录";
        if (text.Contains("No space left")) return "磁盘空间不足";
        if (text.Contains("No such filter")) return "所选 FFmpeg 缺少滤镜，请检查 libass 支持";
        if (text.Contains("Unknown encoder")) return "所选 FFmpeg 缺少编码器，请更换工具或编码方式";
        if (text.Contains("not currently supported in container") || text.Contains("Could not find tag"))
            return "格式与轨道不兼容，试试 MKV 封装或 AAC 转码";
        if (text.Contains("matches no streams")) return "找不到所选轨道";
        return text.Split('\n').FirstOrDefault(x => x.Length > 0)?.Trim() ?? "媒体处理失败";
    }
}

public sealed class Preferences
{
    public string ToolFolder { get; set; } = "";
    public string OutputFolder { get; set; } = "";
    static string SettingsFile => Path.Combine(Environment.GetFolderPath(
        Environment.SpecialFolder.LocalApplicationData), "AwaMaru", "settings.json");
    public static Preferences Load()
    {
        try { return JsonSerializer.Deserialize(File.ReadAllText(SettingsFile), SettingsJson.Default.Preferences) ?? new(); }
        catch { return new(); }
    }
    public string Save()
    {
        try {
            Directory.CreateDirectory(Path.GetDirectoryName(SettingsFile)!);
            var temp = SettingsFile + "." + Guid.NewGuid().ToString("N") + ".tmp";
            File.WriteAllText(temp, JsonSerializer.Serialize(this, SettingsJson.Default.Preferences));
            File.Move(temp, SettingsFile, true);
            return "";
        } catch (Exception e) { return "设置仅本次有效 · " + e.Message; }
    }
}

[JsonSerializable(typeof(Preferences))]
internal partial class SettingsJson : JsonSerializerContext;
