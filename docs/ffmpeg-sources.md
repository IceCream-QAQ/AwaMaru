# AwA丸子头与 FFmpeg 对应源码

本项目在本机启动 FFmpeg 和 ffprobe，随桌面包一起提供的两个工具采用 **GNU GPL 第 3 版或更新版本**。版权归 FFmpeg 开发者及其他贡献者所有。软件不提供任何担保。可以按许可条款使用、研究、修改和再分发。

## 从下载页取回源码

在 [Actions 构建记录](https://github.com/IceCream-QAQ/AwaMaru/actions/workflows/package.yml) 中打开与安装包相同的一次运行。页面摘要和 Artifacts 都提供 **AwaMaru-FFmpeg-Sources-加提交编号**，与下载程序使用同一账号权限，不另收费。程序内「设置」可定位 `SOURCES.txt`，其中有该次源码包的链接。也可用下方的固定地址取得上游源码。

| 文件 | 内容 |
| --- | --- |
| `AwaMaru.tar.gz` | 此次提交的应用源码、打包脚本和测试 |
| `ffmpeg.tar.gz` | Windows、Linux 使用的 FFmpeg 源码 |
| `btb-build.tar.gz` | 对应版本的 FFmpeg-Builds 配方、工具链说明和补丁 |
| `jellyfin.tar.gz` | macOS 使用的 Jellyfin FFmpeg 源码、构建脚本及 Debian 补丁系列 |
| `notices/FFmpeg-dependencies.tsv` | 上游构建输入的项目地址、修订号、配方路径及已收录的源文件名 |
| `notices/FFmpeg-notices.txt` | 收录的第三方组件许可、版权与署名 |
| `ffmpeg-sources.lock`、`SHA256SUMS` | 上游快照的提交与 SHA-256、源码包文件的 SHA-256 |

在解压目录运行 `sha256sum --check SHA256SUMS`。Windows 和 Linux 的共享库与命令行工具来自同一构建。macOS 使用静态链接。AwA丸子头保留了上游二进制内容，筛选了需分发的文件，调整了目录、Linux 库文件名和入口软链接。项目未改动 FFmpeg 源码或其中的 IJG 文件。This software is based in part on the work of the Independent JPEG Group.

## 固定源码和构建方法

**Windows 与 Linux** 使用 [FFmpeg 945159fc](https://codeload.github.com/FFmpeg/FFmpeg/tar.gz/945159fc5ba05803b630b64bfe62ace6d50b85ad) 和 [FFmpeg-Builds c749f2e6](https://codeload.github.com/FFmpeg-Builds/FFmpeg-Builds/tar.gz/c749f2e6531ef8ff4b83c5babe7af739d5243aa6)。对应[上游 2026-11-30 构建](https://github.com/FFmpeg-Builds/FFmpeg-Builds/releases/tag/autobuild-2026-11-30-12-45)。解压 `btb-build.tar.gz`，阅读其中的 README、`.github/workflows/build.yml`、`scripts.d/`、`variants/`、`images/` 和 `patches/`。构建需要 Bash、Docker 和对应交叉工具链。先准备基础镜像和依赖，再运行目标命令。

```bash
# 在 FFmpeg-Builds 源码目录中执行，以 Linux amd64 为例
./download.sh
./makeimage.sh linux64 gpl-shared 8.1
./build.sh linux64 gpl-shared 8.1
```

另两个目标为 `win64` 和 `linuxarm64`。上游 `build.sh` 默认克隆会移动的 release/8.1 分支。重建时应在该脚本的 `cd ffmpeg` 之后、`./configure` 之前加上 `git checkout --detach 945159fc5ba05803b630b64bfe62ace6d50b85ad`，或用随附的同提交源码替换该克隆。不要用当前分支头替代。按上游工作流和对应配方固定依赖，参考包内 `SOURCES.txt` 中的两份 configure 参数。不能保证不同工具链生成的字节完全相同。

**macOS Apple 芯片** 使用 [Jellyfin FFmpeg 7250de83](https://codeload.github.com/jellyfin/jellyfin-ffmpeg/tar.gz/7250de8375a4959ac1c25c139ce9789fdac199fb)，对应 [v8.1.3-2](https://github.com/jellyfin/jellyfin-ffmpeg/releases/tag/v8.1.3-2)。这是 Jellyfin 维护的 FFmpeg 分支。解压 `jellyfin.tar.gz`，参考 `builder/Buildmac.md` 与 `.github/workflows/_meta_mac_portable.yaml`。在干净的 Apple 芯片构建环境中配置 Xcode、Homebrew 和工作前缀后，运行 `./builder/buildmac.sh arm64`。该脚本会调整构建机上的工具、按 `builder/scripts.d/` 编译依赖，并通过 quilt 应用 `debian/patches/series` 列出的补丁。上游变更和日期见 `debian/changelog` 及各补丁头。

## 获取第三方源文件

本包内含 x264、两个版本的 x265、libass、LAME、Opus、Xvid 等源文件。其他构建输入通过上游服务器提供。并非所有第三方项目都离线收录。下载 [依赖索引](https://github.com/IceCream-QAQ/AwaMaru/blob/master/licenses/FFmpeg-dependencies.tsv) 和[获取脚本](https://github.com/IceCream-QAQ/AwaMaru/blob/master/scripts/get-source.py)，或直接使用源码包中的同名文件。

索引按构建器列出候选输入，包含替代平台和不同功能选项。实际选择由对应配方的 `ffbuild_enabled` 和配置参数决定。先按平台选择 `btb-build` 或 `jellyfin`。最后一列有文件名时可以直接解压，标为 `-` 时从该行仓库取指定修订。使用 Git、Subversion 或 curl 直接下载，不需要运行本应用。

```sh
# 在源码包解压目录下，不指定目标目录时仅打印记录
python3 get-source.py btb-build x265
python3 get-source.py jellyfin x265
python3 get-source.py btb-build libmp3lame ./lame
python3 get-source.py jellyfin harfbuzz
```

多条记录可用完整配方路径和 `--revision` 选择。Git 子模块及配方额外下载的输入依照对应脚本的 `ffbuild_dockerdl`、`ffbuild_dockerbuild` 和源码内的锁文件获取。Xvid 用上游公开的匿名 SVN 用户。文件中的 `repository` 和 `revision` 也可直接交给 Git 或 SVN。若任一来源失效，请通过[项目问题页](https://github.com/IceCream-QAQ/AwaMaru/issues)提供包名与提交号，以便维护者恢复下载。

## 已发布的旧包

以下四次运行使用相同的两个 FFmpeg 源码版本和相同构建配方提交。上方的源码快照和依赖索引同样适用。获取旧版应用源码请使用表中对应的提交。旧包没有独立源码附件，包内链接不会因后续提交自动改变。

| 运行 | 应用源码 | Windows / Linux 构建变体 |
| --- | --- | --- |
| [1](https://github.com/IceCream-QAQ/AwaMaru/actions/runs/51328786118) | [9fbabfd](https://github.com/IceCream-QAQ/AwaMaru/archive/9fbabfd571349c8aff559ea4f880750df03268c3.tar.gz) | gpl 8.1 |
| [2](https://github.com/IceCream-QAQ/AwaMaru/actions/runs/51329288732) | [ddd5fa2](https://github.com/IceCream-QAQ/AwaMaru/archive/ddd5fa25eb47ddeb7b7d92f40a050c0c195c8c0e.tar.gz) | gpl 8.1 |
| [3](https://github.com/IceCream-QAQ/AwaMaru/actions/runs/51332402054) | [0ace3dd](https://github.com/IceCream-QAQ/AwaMaru/archive/0ace3ddf9ad8b44fb8d0bc29d115238ee217a8a3.tar.gz) | gpl 8.1 |
| [4](https://github.com/IceCream-QAQ/AwaMaru/actions/runs/51335054407) | [005a8a7](https://github.com/IceCream-QAQ/AwaMaru/archive/005a8a765e6050b1e83b48a7bc7b1fe2fdfe76e2.tar.gz) | gpl-shared 8.1 |

[FFmpeg 官方网站](https://ffmpeg.org/) · [GPLv3 全文](https://opensource.org/license/gpl-3.0) · [项目构建说明](https://github.com/IceCream-QAQ/AwaMaru/blob/master/docs/guide.md)
