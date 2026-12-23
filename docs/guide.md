# 使用与构建

## 下载桌面应用

每次推送到 `master` 都会在 [GitHub Actions](https://github.com/IceCream-QAQ/AwaMaru/actions/workflows/package.yml) 上分别构建四个平台。登录 GitHub 后，打开对应的运行记录，在 **Artifacts** 区域下载文件。同一运行中的 `AwaMaru-FFmpeg-Sources-<提交号>` 提供[应用和 FFmpeg 的对应源码、构建脚本及依赖获取说明](ffmpeg-sources.md)。应用通过 .NET NativeAOT 编译，包含 FFmpeg 和 ffprobe，无需安装 .NET 或 JDK。

| 系统 | 下载文件 | 使用方式 |
| --- | --- | --- |
| Windows amd64 | `AwaMaru-windows-amd64.zip` | `AwA丸子头/AwA丸子头.exe` |
| Windows amd64 | `AwaMaru-windows-amd64.msi` | 双击安装，通过开始菜单启动 |
| Linux amd64 | `AwaMaru-linux-amd64.tar.gz` | `./AwaMaru/AwaMaru` |
| Linux aarch64 | `AwaMaru-linux-aarch64.tar.gz` | `./AwaMaru/AwaMaru` |
| Linux amd64 | `AwaMaru-linux-amd64.AppImage` | 加执行权限后运行 |
| Linux aarch64 | `AwaMaru-linux-aarch64.AppImage` | 加执行权限后运行 |
| macOS aarch64 | `AwaMaru-macos-aarch64.dmg` | 打开磁盘映像，将应用拖到 Applications |

便携压缩包需要完整解压。Windows 和 Linux 的 ffmpeg、ffprobe 共享一套 DLL 或 SO，请保留工具目录结构。macOS 使用 Jellyfin 提供的静态版，应用采用本地临时签名，未做 Apple 公证。

Linux 需要图形桌面和中文字体。GitHub 下载后可能没有执行权限，请执行 `chmod +x AwaMaru-linux-*.AppImage`。未安装 FUSE 时可以加 `--appimage-extract-and-run` 启动。

## 批量处理

1. 用「添加文件」多选，或直接拖放文件。列表中点选一行可以查看媒体信息。批量任务会处理列表中的所有文件。
2. 日常压制可以直接用「日常均衡」，默认 H.264、MP4、CRF 22、原始尺寸和帧率，保留所有音轨并转为 AAC 192 kbps。「小体积」改用 H.265 和 CRF 27，画面高度最多 720 像素。输出大小取决于片源。
3. 默认保存到源文件旁，也可指定统一输出目录。输出名包含操作后缀，同名时添加序号。程序会先写临时文件，成功后才移到目标路径。
4. 「加入队列」记录当时的参数。「开始压制」等按钮会把当前操作加入队列，并按顺序执行全部等待项。已有相同的未完成任务会复用。可以取消单项、完成本项后暂停、查看错误、重试或定位成片。

队列只保存在本次会话中。退出会清空队列，存在未完成任务时会提示确认。设置只保存自选的工具目录和输出目录。

## 五种操作

| 页面 | 能做什么 | 使用提示 |
| --- | --- | --- |
| 视频压制 | H.264、H.265，MP4、MKV，速度、分辨率、帧率、音频处理 | 点「质量 CRF」左侧双箭头切到平均码率。CRF 越低通常画质越好、文件越大。选择分辨率限制最大高度，保持比例。 |
| 音频转换 | MP3、AAC、FLAC、WAV、Opus，指定音轨、声道、响度和适用的码率或采样率 | AAC 保存为 M4A。选择响度标准化会启用单遍 loudnorm，目标为 −16 LUFS。 |
| 字幕处理 | 烧录到画面，或封装一条可开关的软字幕 | 自动查找同目录同名 ASS、SRT、SSA、VTT，建议 UTF-8。手动指定的字幕应用到本批所有视频。MP4 软字幕会转为 mov_text，保留 ASS 样式优先选 MKV。 |
| 封装合并 | 直接复制音视频流，保留、替换、追加音轨，选择是否带上内置字幕 | 追加或替换时采用外部文件的第一条音轨。各输入保持原时长。 |
| 轨道抽取 | 按序号抽出音频、视频或字幕 | 支持 MKA、M4A、MKV、SRT、ASS 和 MKS。图片字幕用 MKS 保存原轨，未提供文字识别。 |

同一文件中各类轨道独立编号，从 1 开始。视频压制与字幕处理取第一条非封面视频流。普通视频压制默认输出 8 位 yuv420p，使用 CPU 编码。HDR 源未做专门的色调映射。直接复制时，轨道和目标容器必须兼容。若 MP4 封装失败，可尝试 MKV。

命令预览按当前选中的文件生成。为避免路径中的标点影响字幕滤镜，烧录时程序会将字幕复制到独立临时目录，命令里用 overlay.srt 或对应扩展名。手动重放该命令前，请在工作目录准备同名字幕副本。

## 从源码构建

安装 .NET SDK 10.0.405 和 JDK 21。工程基于 DotKt 0.9.37、kAwA 0.1.0-preview.1 和 AwAUI 0.3.8，依赖由 [NuGet.Config](../NuGet.Config) 指定的公开源提供。

可以用 Rider 打开 [AwaMaru.slnx](../AwaMaru.slnx)，也可以从仓库根目录执行以下命令。

```sh
dotnet restore AwaMaru.slnx --locked-mode
dotnet build AwaMaru.slnx --no-restore -m:1
dotnet run --project App --no-build
```

程序会在应用旁的 `tools` 目录和系统 PATH 中查找 `ffmpeg` 与 `ffprobe`。也可以在「设置」中选择同时包含两者的目录。视频压制用到 libx264 或 libx265，字幕烧录需要 libass，MP3 和 Opus 转码分别需要 libmp3lame 和 libopus。

## NativeAOT

日常开发可直接运行 Kotlin 工程。发布时由 [Native](../Native/Native.csproj) 提供可执行入口，原生编译器将 Kotlin 界面与 .NET 代码一起编译成目标平台的机器码。桌面 UI 仍由 kAwA 构建。设置使用 System.Text.Json 源生成。

## 测试

将 ffmpeg 和 ffprobe 加入 PATH 后，用 Bash 执行 `./Tests/run.sh`。脚本会在临时目录生成双音轨视频和中文字幕，验证转码、选轨、字幕往返、取消、重试和重名保护。离屏窗口测试会模拟文件选择、拖放和点击，并将截图保存到同一临时目录。

## 打包

[打包工作流](../.github/workflows/package.yml) 也可以通过 **Run workflow** 手动启动。每个任务都在目标系统和架构上构建，解压成品运行媒体和离屏界面测试，通过后独立上传。只上传应用包，不创建 Release。

在对应平台的仓库根目录执行以下命令可以复现流水线。需要 Bash、Git、Subversion、curl、Python 3.11+ 和对应的 NativeAOT 工具链。

- Windows 使用 Git Bash、PowerShell 7、Visual Studio C++ 桌面工具及 Windows SDK。脚本在临时目录安装 WiX 5.0.2，并以管理方式解包 MSI 校验文件。
- Linux 使用 clang、zlib1g-dev、desktop-file-utils、squashfs-tools 和中文字体。脚本按架构下载并校验 appimagetool 和 type2-runtime。
- macOS 使用 Xcode 命令行工具、iconutil、codesign 和 hdiutil。磁盘映像验证会临时只读挂载并自动卸载。

将 `rid` 设为 `win-x64`、`linux-x64`、`linux-arm64` 或 `osx-arm64`。

```sh
rid=linux-x64
python3 scripts/ffmpeg_sources.py --cache .source-cache --output artifacts/sources
python3 scripts/fetch-ffmpeg.py "$rid" tools
./scripts/publish.sh "$rid" tools
./Tests/package.sh "$rid"
```

可直接将同一提交的源码附件解压到 `artifacts/sources`，跳过第一步。手动打包只接受具有匹配的许可、来源和文件清单的工具目录。下载脚本要求目标目录尚不存在，重复打包前请移走 `artifacts/<rid>/` 中的旧产物。

[下载脚本](../scripts/fetch-ffmpeg.py) 固定了各平台的上游发行文件和 SHA-256。Windows 和 Linux 使用 [FFmpeg-Builds 的 GPL 共享库月末快照](https://github.com/FFmpeg-Builds/FFmpeg-Builds/releases/tag/autobuild-2026-11-30-12-45)，macOS 使用 [Jellyfin FFmpeg](https://github.com/jellyfin/jellyfin-ffmpeg/releases/tag/v8.1.3-2)。升级或上游快照过期前，请同时更新下载地址、校验值和对应源码链接。每个流水线产物的 `licenses/SOURCES.txt` 记录了来源和编译选项。

[第三方软件与许可](../licenses/README.md)
