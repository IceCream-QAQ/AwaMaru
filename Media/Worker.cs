// SPDX-License-Identifier: GPL-3.0-or-later

using System.Collections.Concurrent;
using System.Globalization;
using System.Text;

namespace Maru.Media;

// A worker owns all child processes and disposable previews in one window.
public sealed class Worker : IDisposable
{
    readonly CancellationTokenSource lifetime = new();
    readonly SemaphoreSlim probes = new(2);
    readonly ConcurrentDictionary<int, Task> active = new();
    readonly string scratch = Directory.CreateTempSubdirectory("awamaru-").FullName;
    readonly Action<Action> dispatch;
    int serial;
    public Worker(Action<Action> dispatch) => this.dispatch = dispatch;
    void Post(Action act)
    {
        if (!lifetime.IsCancellationRequested) dispatch(() => { if (!lifetime.IsCancellationRequested) act(); });
    }
    void Run(Func<Task> work)
    {
        int id = Interlocked.Increment(ref serial);
        var task = Task.Run(work);
        active[id] = task;
        _ = task.ContinueWith(t => active.TryRemove(id, out _));
    }

    // Await native AwAUI pickers without ever blocking the main thread.
    public void Receive<T>(Task<T> task, Action<T> success, Action<string> error)
    {
        _ = ReceiveAsync(task, success, error);
    }
    async Task ReceiveAsync<T>(Task<T> task, Action<T> success, Action<string> error)
    {
        try {
            var value = await task.ConfigureAwait(false);
            Post(() => success(value));
        } catch (OperationCanceledException) { }
        catch (Exception e) { Post(() => error(e.Message)); }
    }
    public void CheckTools(Tools tools, Action<string> success, Action<string> error) => Run(() => {
        try { var v = tools.Check(); Post(() => success(v)); }
        catch (Exception e) { Post(() => error(e.Message)); }
        return Task.CompletedTask;
    });

    public void Inspect(Tools tools, string path, Action<MediaInfo> success, Action<string> error) => Run(async () => {
        var token = lifetime.Token;
        await probes.WaitAsync(token);
        try {
            if (!File.Exists(path)) throw new FileNotFoundException("文件不存在或无法访问");
            var json = await tools.Capture(true, ["-v","error","-protocol_whitelist","file,pipe",
                "-show_entries","format=duration:stream=codec_name,codec_type,width,height,avg_frame_rate,sample_rate,channels:stream_tags=language:stream_disposition=attached_pic",
                "-of","json","-i",path], token);
            var info = new MediaInfo(path, json);
            if (info.Video.Length > 0) {
                var thumb = Path.Combine(scratch, Guid.NewGuid().ToString("N") + ".png");
                try {
                    await tools.Capture(false, ["-hide_banner","-loglevel","error","-nostdin","-protocol_whitelist","file,pipe",
                        "-ss", Math.Min(1, info.Seconds / 4).ToString("0.###", CultureInfo.InvariantCulture),
                        "-i",path,"-map","0:V:0","-frames:v","1","-vf","scale=256:144:force_original_aspect_ratio=decrease,pad=256:144:(ow-iw)/2:(oh-ih)/2",
                        "-update","1",thumb], token);
                    if (File.Exists(thumb)) info.Thumb = thumb;
                } catch (Exception) when (!token.IsCancellationRequested) { /* Thumbnail is optional. */ }
            }
            Post(() => success(info));
        } catch (Exception e) { Post(() => error(e.Message)); }
        finally { probes.Release(); }
    });

    public CancellationTokenSource Encode(Tools tools, string[] arguments, string output, string subtitle,
        double duration, Action<int,string> progress, Action<string,string> finished)
    {
        var source = CancellationTokenSource.CreateLinkedTokenSource(lifetime.Token);
        CancellationToken ct = source.Token;
        Run(async () => {
            string id = Guid.NewGuid().ToString("N");
            string temp = Path.Combine(Tools.Parent(output), ".awamaru-" + id + ".partial." + Tools.Ext(output));
            string cwd = Path.Combine(scratch, id);
            var log = new StringBuilder();
            string outcome = "failed";
            try {
                ct.ThrowIfCancellationRequested();
                Directory.CreateDirectory(cwd);
                // A simple relative alias keeps quotes, drive letters and punctuation out of libavfilter syntax.
                if (subtitle != "") File.Copy(subtitle, Path.Combine(cwd, "overlay." + Tools.Ext(subtitle)));
                if (File.Exists(output)) throw new IOException("目标文件已存在，请重试以自动更名");
                using var proc = tools.Start(false, arguments.Append(temp), cwd);
                using var reg = ct.Register(() => Tools.Stop(proc));
                var drain = Task.Run(async () => {
                    while (await proc.StandardError.ReadLineAsync() is { } line) {
                        log.AppendLine(line);
                        if (log.Length > 16000) log.Remove(0, log.Length - 12000);
                    }
                });
                string speed = "";
                int percent = 0;
                while (await proc.StandardOutput.ReadLineAsync() is { } line) {
                    if (line.StartsWith("out_time_us=") && duration > 0 && long.TryParse(line[12..], out long us))
                        percent = Math.Clamp((int)(us / 10000.0 / duration), 0, 99);
                    if (line.StartsWith("speed=")) speed = line[6..].Trim();
                    if (line.StartsWith("progress=")) {
                        var value = percent;
                        var rate = speed == "N/A" ? "" : speed;
                        Post(() => progress(value, rate));
                    }
                }
                await proc.WaitForExitAsync();
                await drain;
                ct.ThrowIfCancellationRequested();
                if (proc.ExitCode != 0) throw new IOException("FFmpeg 退出码 " + proc.ExitCode);
                if (!File.Exists(temp) || new FileInfo(temp).Length == 0) throw new IOException("输出为空");
                File.Move(temp, output, overwrite:false);
                outcome = "done";
            } catch (Exception e) {
                if (ct.IsCancellationRequested) outcome = "cancelled";
                else log.AppendLine(e.Message);
            } finally {
                try { File.Delete(temp); } catch { }
                try { Directory.Delete(cwd, true); } catch { }
                Post(() => finished(outcome, log.ToString().Trim()));
            }
        });
        return source;
    }
    public void Dispose()
    {
        lifetime.Cancel();
        try { Task.WaitAll(active.Values.ToArray(), 3500); } catch { }
        try { Directory.Delete(scratch, true); } catch { }
    }
}
