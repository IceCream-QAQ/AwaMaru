# AwA丸子头

用 [DotKt](https://github.com/tmyt/dotkt) 和 [kAwA](https://github.com/IceCream-QAQ/kAwA) 编写的 FFmpeg 桌面工具箱。

拖入文件即可批量压制视频、转换音频、处理字幕、封装或抽取轨道。执行前可以预览和复制 FFmpeg 命令。

![AwA丸子头视频压制界面](assets/preview.png)

## 运行

安装 .NET 10 SDK 和 JDK 21 后，在仓库根目录启动应用。

```sh
dotnet run --project App
```

将 `ffmpeg` 和 `ffprobe` 加入 PATH，或在应用设置中选择它们所在的目录。

[下载构建产物](https://github.com/IceCream-QAQ/AwaMaru/actions/workflows/package.yml) · [FFmpeg 对应源码](docs/ffmpeg-sources.md) · [使用与构建](docs/guide.md) · [GPL-3.0-or-later](LICENSE) · [第三方许可](licenses/README.md)
