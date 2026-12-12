# 架构与取舍

> 本文记录的是实现过程中真实测量过的结论，包含五次推翻原设计的地方（原生二进制 / W^X /
> 不需要 MCP / 免 root 用 PRoot / 从手工 Alpine jail 换成 Debian 13 rootfs）。

## 1. 目标与候选方案

要做「RikkaHub 那样的界面 + 真能操作设备的 Agent」，只有三条路：

| 方案 | 优点 | 问题 |
| --- | --- | --- |
| A. 自己实现 Agent 循环，直连 Messages API | 完全可控 | 要重造工具系统、上下文管理、权限、压缩……等于重写 Claude Code |
| B. Termux / proot 里装 CLI，App 只做 UI | 最省事 | 用户必须另装 Termux 并手动配环境，体验断裂 |
| C. 把官方 CLI 内置进 APK，App 负责启动与解析 | 一条命令装完，升级跟官方 | 要解决"官方二进制怎么在 Android 上跑" |

选 C。难点全部集中在下面三节。

## 2. 关键发现：2.x 已经不是 Node 程序

```
$ curl -s https://registry.npmjs.org/@anthropic-ai/claude-code/latest
bin   = {"claude":"bin/claude.exe"}
deps  = {}
optionalDependencies = {
  @anthropic-ai/claude-code-linux-arm64:      2.1.318,
  @anthropic-ai/claude-code-linux-arm64-musl: 2.1.318,
  @anthropic-ai/claude-code-linux-x64:        … }
unpackedSize = 190570        ← 本体只有 190 KB
```

真正的程序在平台包里。下载 `@anthropic-ai/claude-code-linux-arm64`（**glibc** 变体，不是
`-musl`）并解析 ELF 头：

```
ELF64: true   type: EXEC   machine: AARCH64
PT_INTERP: /lib/ld-linux-aarch64.so.1      ← glibc，由 Debian rootfs 提供
DT_NEEDED: libc.so.6, libm.so.6, libpthread.so.0, libdl.so.2, librt.so.1
size: 337,438,136 B (321.8 MiB)             ← tarball 158,364,311 B
```

三个结论：

1. **不需要 Node**。所谓"内置 Node + npm 包"针对的是 1.x 时代（纯 `cli.js`）；
   2.x 之后要跟官方最新版，只需要"平台二进制 + 它依赖的 libc 运行时"。
2. **需要一整套 glibc 用户态**，而不只是一个加载器。二进制还依赖 `libc.so.6`、`libm.so.6`、
   `libpthread.so.0`、`libdl.so.2`、`librt.so.1` 等共享库，`PT_INTERP` 只是入口
   （C++/Rust 运行库是静态链进二进制的，所以没有 `libstdc++` 依赖）。手工凑这些库既容易漏，
   也跟不上上游发版，所以直接用**官方 `debian:13` rootfs**：glibc、coreutils
   都是现成的，缺的工具再用 apt 装。
3. **必须是绝对路径上的 `/lib/ld-linux-aarch64.so.1`**。Android 的 `/lib` 属于系统分区
   （多数机型只是 `/system/lib64` 的软链），既不可写也不保证存在，于是用 **chroot**
   把私有目录树变成 `/` 是最干净的解法（Debian 13 是 usrmerge，`/lib` → `/usr/lib`，
   两种写法都能命中同一个文件）。

> 早期版本用的是 `-linux-arm64-musl` + 手搓 Alpine 小 jail（musl loader + busybox + bash）。
> musl 变体要求加载器出现在 `/lib/ld-musl-aarch64.so.1`，同样需要 chroot，但库依赖要自己
> 一个个补。换成官方 Debian rootfs 之后，这段拼装逻辑整体删掉了，`Registry.kt` 里的
> `npmPackage` 指向 glibc 变体。

## 3. 关键发现：Android 10 的 W^X，以及 targetSdk 28 + PRoot 的解法

Android 10 起，`targetSdk ≥ 29` 的应用**不允许 exec() 自己 home 目录里的文件**：

- sepolicy 变更：<https://android-review.googlesource.com/c/platform/system/sepolicy/+/804149>
- Google 明确答复（"working-as-intended"）：<https://issuetracker.google.com/issues/128554619>
- 官方文档：<https://developer.android.com/about/versions/10/behavior-changes-10#execute-permission>
- 现实案例：Termux 至今仍 `targetSdk 28`，否则无法启动 shell

我们的 CLI 恰好就是"运行时下载、放进应用目录的可执行文件"。解法与 Termux / dsh-Go 一致：

1. **targetSdk 固定 28**（`app/build.gradle.kts` 里有注释）。这是有意为之，不是忘了升级；
   升到 29+ 后 PRoot 和 jail 内二进制都无法执行。
2. **PRoot 本体放在 jniLibs**。Android 安装时会把 `lib*.so` 解到 `nativeLibraryDir`
   （应用自有、可执行）。`tools/fetch-proot.py` 下载 Termux 的 `proot` / `loader` /
   `libtalloc` / `libandroid-shmem`，把 `libtalloc.so.2` 改名成 `libtalloc.so` 并原地
   改写 `DT_NEEDED`（等长、NUL 填充，不移动 ELF 偏移）。
3. **guest rootfs 仍在 filesDir**：`filesDir/engine/jail`。targetSdk 28 允许执行这里的文件。
4. **有 root 时**：jail 改放 `/data/adb/claudroid`（Magisk 地盘，可执行、可持久），
   由 root shell 组装，用 busybox `chroot` 启动；写失败退回 `/data/local/tmp/claudroid`。

运行时关键点：

```kotlin
// ProotRunner：libproot.so 依赖同目录的 libtalloc.so / libandroid-shmem.so
env["LD_LIBRARY_PATH"] = proot.parentFile.absolutePath
env["PROOT_LOADER"] = loader.absolutePath
env["PROOT_TMP_DIR"] = cacheDir/proot-tmp
env["PROOT_NO_SECCOMP"] = "1"     // 部分 Android 10+ 内核过滤 ptrace/seccomp
argv = [proot, "-0", "-r", jail, "-w", "/work", ...binds, "--link2symlink", "--kill-on-exit",
        "/opt/claude/<ver>/claude", ...]
```

没有 root 时，PRoot 把工作区、HOME、`/dev`、`/dev/pts`、`/proc`、`/sys`、`/system`、
`/apex`、`/vendor`、`/odm`、`/product`（存在才 bind）和可读的 `/sdcard` 映射进 guest。
`/dev/pts` 必须单独列出：Android 的 devpts 是 `/dev` 下的独立挂载，只映射 `/dev`
不会把 PTY 从机带进 guest，`script(1)` 会以 `failed to create pseudo-terminal` 退出。


## 4. 容器里有什么

有 root 时在 `/data/adb/claudroid/`（不可写则退回 `/data/local/tmp/claudroid`）；没有 root
时同一套布局在 `filesDir/engine/jail/`，由 PRoot 当 rootfs 使用。两边都是官方
`debian:13` 的 OCI layer（压缩 blob 49,778,604 B，解开约 135 MB / 5443 个条目），
再按需 apt 装工具。

```
/data/adb/claudroid/                    （或 filesDir/engine/jail/）
├── lib/ld-linux-aarch64.so.1          Debian glibc 加载器（usrmerge 下软链到 usr/lib/aarch64-linux-gnu/）
├── usr/lib/aarch64-linux-gnu/         libc.so.6、libm.so.6、librt.so.1 …（base 自带）
├── bin/bash → usr/bin/bash            base 自带（标准镜像同样只有 required 包，bash、grep、sed、mawk、tar、gzip 都自带）
├── usr/bin/{git,curl,xz,less}         apt: git curl xz-utils less（base 没有）
├── usr/bin/{top,ps,ip,ping,nano,…}    apt: procps psmisc iproute2 iputils-ping whiptail nano file wget unzip zip
├── etc/ssl/certs/ca-certificates.crt  apt: ca-certificates（base 没有 CA bundle）
├── usr/share/zoneinfo                 base 自带（tzdata 509 个条目）
├── opt/claude/<version>/claude        官方 glibc 二进制（337,438,136 B，只保留当前版本）
├── etc/debian_version                 Debian 13（"13.7"）
├── etc/claudroid-rootfs               镜像 tag + layer digest，供日志/排障
├── etc/resolv.conf                   当前网络的 DNS（ConnectivityManager 优先）
├── etc/hosts, hostname, passwd, group
├── etc/apt/sources.list.d/debian.sources   trixie / trixie-updates / trixie-security（默认 aliyun；更新失败时改写为 deb.debian.org 重试）
├── etc/apt/apt.conf.d/99claudroid     APT::Sandbox::User=root、重试 3 次、超时 30 s
├── root/                             HOME，`~/.claude` 会话记录落在这里
│   └── .claude/settings.json         CLI 用户设置；启动前由 CliSettings 合入 skipWebFetchPreflight
├── work/                             当前工作区的 bind mount（默认 files/workspace，可在界面切换/新建）
└── dev/ proc/ sys/ system/ data/ sdcard/ tmp/   挂载点
```

工具列表是固定的（`Toolchain.TOOL_PACKAGES`）：`bash git grep coreutils sed mawk tar gzip
xz-utils curl ca-certificates less procps psmisc iproute2 iputils-ping whiptail nano file
wget unzip zip ncurses-term`。标准镜像与 slim 的已安装包相同（多出的约 40 MB 只是文档 /
manpage），bash、grep、sed、mawk、tar、gzip 仍然自带；apt 补的是 git、curl、xz、less、
CA bundle 以及 top / ps / ip / ping 等常用工具和它们的依赖。

PRoot 用 `--link2symlink` 模拟硬链接：apt 解包 `unzip` 时会把 `/usr/bin/unzip` 和
`zipinfo` 变成指向 `<jail>/.proot.l2s.*` 的符号链接，链接内容是**宿主绝对路径**。
容器先在 `jail.new` 里装好、再整体改名成正式路径，这些链接就会全部悬空——`command -v
unzip` 失败而 dpkg 仍认为已安装，下次更新 CLI 便报 `TOOLS_MISSING`。因此激活新 jail
后会把指向旧路径的 l2s 链接重写到新路径（`Toolchain.rewriteMovedLinks`；root 模式在
`su` 下用 `l2sRepairScript`，遇到仍有挂载的 jail 直接跳过）。已有安装会在下次更新前做
同样的修复，`toolsScript` 还会对“dpkg 说已安装但命令不存在”的工具做一次
`apt-get install --reinstall`。

apt 失败会重试 3 次；`APT::Sandbox::User` 必须改成 root，因为 PRoot 把 app uid 呈现成
uid 0，`_apt` 沙箱用户打不开自己的文件。`debian.sources` 用 deb822，默认只写
`http://mirrors.aliyun.com/…` 一个源：deb822 的多个 `URIs:` 会被 apt 当成多个独立
source 同时抓取索引，并不能按请求回退，写两个地址反而会让大陆网络继续请求
`deb.debian.org`。apt update 带 `--error-on=any`（否则源全挂时 apt 只记 warning 并返回
0）重试 3 次仍失败后，`toolsScript` 输出 `APT_MIRROR_FALLBACK`、用 `officialAptSources()`
把 `debian.sources` 覆盖为 `http://deb.debian.org/…`，再重试 3 次；仍失败才报
`APT_UPDATE_FAIL`。必须是 http：`ca-certificates` 正是由这次 apt 安装的，https 在新
rootfs 上会直接失败。

这两份配置（DNS/gai 与 apt 源）都由 `Toolchain.networkFiles()` 生成：安装时写进新树，
之后每次 App 启动 `refreshNetworkConfig()` 都会比对并重写已有 jail，所以旧安装（只写了
`deb.debian.org`）不需要重装，下次启动/升级就会迁移到 aliyun 镜像版本。root 模式写
`/data/adb` 时走 `netConfigScript`，`safeEtcPath` 只允许 `etc/` 下的普通路径，并自动
`mkdir -p` 诸如 `etc/apt/sources.list.d` 的父目录。

WebFetch 抓取前会先请求 `api.anthropic.com/api/web/domain_info` 做域名黑名单检查；受限
网络里该域名通常不可达（或经代理时证书校验失败），于是一次 WebFetch 都还没请求目标页
就先报错。`CliSettings` 在启动 CLI 前把 `skipWebFetchPreflight: true` 合入
`$HOME/.claude/settings.json`（保留用户已有键；文件不是 JSON 对象时不覆盖），让 WebFetch
直接抓取目标页，同时不再把每个访问过的域名发给 Anthropic。`HOME` 在 PRoot、chroot 和
直启三种模式下都指向 `filesDir/home`，所以只写这一处即可覆盖所有启动方式。

CLI 的外部请求（WebFetch、Bash 里的 `curl`/`git`、API）只认进程环境里的
`HTTPS_PROXY`/`HTTP_PROXY`，而 Android 的 VPN 是 TUN 分流：按应用代理时，被排除的
应用根本收不到 VPN 路由，浏览器能开 GitHub 不代表 jail 也能。`EngineProxy` 因此把
代理写进每个 turn 的环境：

- 设置里的 `networkProxy` 非空时用它（`host:port` 自动补 `http://`，保留账号密码）；
  只支持 HTTP/HTTPS，Claude Code 不支持 SOCKS。
- 留空则跟随 Android 当前网络的 HTTP 代理（`LinkProperties.httpProxy`，兼容会在
  VPN 上设置代理的应用；取不到再退回 `ProxySelector`），与 App 自身 HTTP 栈一致。
- `NO_PROXY` 固定含 loopback（OpenAI 兼容代理走 `127.0.0.1`）；Base URL 是内网/本机
  时也加入，避免把本来可用的 API 端点送进代理。
- 环境在每个 turn 启动时重新计算，改设置或切网络后下一条消息即生效；工作区终端
  （`ShellPlan.proxyEnv`）同样带上，`extraEnv` 仍然最后合并、可以覆盖。
- 安装期的 apt 不使用该代理：默认走国内镜像；受限网络请先换网络完成安装。

组装分两种：无 root 时直接在应用私有目录解包（`TarGz.extractAll`，Java NIO 改权限）；
有 root 时先解到应用缓存 `rootfs-stage`，再让 root shell `cp -a` 到 `/data/adb`，
`chown -Rh 0:0`、`chmod 1777 tmp`，最后断言 `etc/debian_version`、`bin/bash`、
`opt/claude/<version>/claude` 都存在（`Toolchain.assembleAsRoot`）。

**安装是分阶段的，不是原地改**：整个新树先建成 `<jail>.new`，在里面跑 apt 和校验，
全部通过后才把 `<jail>` 改名成 `<jail>.old`、`<jail>.new` 改名成 `<jail>`，然后删掉
`.old`；换位失败会把 `.old` 挪回去。`install.json` 只在换位成功之后写，所以任何一步
失败，App 仍然指向旧安装。`activate()` / `swapAsRoot()` / `swapLocal()` 负责这段。

启动脚本（`engine/turn.sh`，每个 turn 生成一次）大致是：

```sh
#!/system/bin/sh
export ANTHROPIC_BASE_URL='…' ANTHROPIC_AUTH_TOKEN='…' …
echo $$ > '<filesDir>/engine/turn-<n>.pid'   # exec 之后仍然指向 CLI 本身
export HOME=/root TMPDIR=/tmp SHELL=/bin/bash
R=/data/adb/claudroid
bind_mount() { grep -qs " $2 " /proc/mounts || mount --bind "$1" "$2" 2>/dev/null; }
bind_mount /proc   "$R/proc"
bind_mount /dev    "$R/dev"
bind_mount /dev/pts "$R/dev/pts"   # devpts 是 /dev 下的独立挂载，必须单独 bind
bind_mount /sys    "$R/sys"
bind_mount /system "$R/system"
bind_mount /data   "$R/data"
bind_mount /storage/emulated/0 "$R/sdcard"
bind_mount <workspace> "$R/work"
bind_mount <filesDir>/home "$R/root"
# chroot(1) 会 chdir("/")，cwd 必须在 guest 内设置；默认 /work，设置可指向子目录。
exec /data/adb/magisk/busybox chroot "$R" /bin/sh -c \
  "cd '<guestCwd>' 2>/dev/null || cd /work; exec /opt/claude/<version>/claude -p '…' --output-format stream-json …"
```

刻意的设计：

- **`/system`、`/data` 一起 bind 进去**：Agent 因此能读真实系统、能写 `/data/adb`，
  `magisk --install-module` 才能工作。挂了 `/system` 之后，Android 自己的 `sh`/`toybox`
  （bionic，`PT_INTERP=/system/bin/linker64`，在 jail 里也存在）同样可用，等于白拿一套工具。
- **直接 exec CLI，不再手动套加载器**：二进制自己的 `PT_INTERP` 就指向 jail 里的
  `/lib/ld-linux-aarch64.so.1`，glibc 按默认路径找到其余库。以前 musl 版把 loader 当
  程序参数传，那是为了绕开加载器不在 `/lib` 的问题；Debian rootfs 里不需要这一步。
- **用 `grep /proc/mounts` 而不是 `mountpoint`**：toybox 不保证有 `mountpoint`。
- **每个 turn 一个进程 + `--resume <session_id>`**：CLI 自己保存会话，我们不维护 PTY；
  崩溃或切后台都不会污染下一次对话，代价是每轮约 100 ms 启动。
- **CLI 的 cwd 是「工作区根 / 可选子目录」**：设置 `claudeWorkDir` 存工作区相对路径，
  `ClaudeWorkDir` 做规范化与 canonical 越界校验（拒绝 `..`、绝对路径和逃出工作区的
  符号链接），各启动模式都落到同一目录：PRoot 用 `-w /work/<rel>`，chroot 在 guest 内
  `cd`，直接启动用 ProcessBuilder 的目录。它只改 CLI 的 cwd，`/work` bind 不变。
- **脚本先写 pid 再 `exec`**：我们持有的直接子进程只是 `su`（或 proot），杀掉它并不会
  带走真正写 stdout 的 CLI。停止时按 pid 精确结束 CLI，否则读循环会一直等不到 EOF，
  UI 就卡在「正在停止…」。proot 模式同理：包装脚本 `.claudroid-turn.sh` 放在 HOME
  绑定目录里（guest 侧是 `/root/…`），由 PRoot 以 `/bin/sh <script>` 执行，脚本自己
  写 pid 再 `exec` CLI。
- **只给 `--permission-mode`，不给 `--dangerously-skip-permissions`**：语义更明确，
  也让"默认（只读）/ 只读规划"这些模式真的可用（headless 下需要批准的工具会被直接拒绝）。

### 4.1 bind 挂载比 chroot 进程活得久：删除必须走 `deleteJail`

chroot 会话用 `mount --bind` 把宿主路径（`/proc`、`/dev`、`/system`、`/data`、
`/storage/emulated/0`、工作区、HOME）挂进容器。这些挂载属于 root shell 的 mount
namespace，**chroot 进程退出后它们仍然存在**。此时对容器目录直接 `rm -rf`，删除会
穿过挂载点落进宿主目录：真机上就发生过一次重装把宿主 `/data` 和 `/dev` 清空的事故。

所以项目规则是：任何容器目录的删除都必须经过 `RootExec.deleteJail()`
（应用私有目录走同语义的 `deleteTree()`）：

1. 白名单校验：只允许 `Paths.ROOT_JAIL`、`Paths.ROOT_JAIL_FALLBACK` 及其 `.new` / `.old`
   换位兄弟，或 `filesDir/engine` 下的树；其它路径一律拒绝（`MountTable.isAllowedJail`）。
2. 读 `/proc/mounts`（有 root 时通过 su 读，因为挂载可能在本进程看不到的 namespace 里），
   取 jail 自身及其下所有挂载点，按层级**从深到浅** `umount -l`。
3. 再读一次挂载表，若仍有残留就**拒绝删除**，而不是硬删。
4. `rm -rf --`，最后 `[ -e ]` 断言目录真的没了。

工作区终端另有一个常驻 PTY：guest 里的 util-linux `script(1)` 用 `/dev/pts` 分配伪终端。
启动前会先跑一次 `script -q -c true` 探测；guest 没有可用 devpts 时（例如旧 jail 的
`/dev/pts` 未挂载）降级为无 PTY 的持久 shell 并在终端里提示，而不是直接以退出码 1 结束。
无 PTY 时没有 tty 驱动的 ONLCR，交互式 bash 回显的命令和输出都是裸 `\n`，而 VT 模型按
规范在 LF 时保留列号，整屏会逐行右移成阶梯状。因此 `TerminalSession` 在首次 flush 时按
`.tty` 文件是否存在判定会话有没有 PTY，无 PTY 才把裸 LF 补成 CRLF（对已有 CRLF 幂等，
单独的 `\r` 进度条不受影响）；不要把这个转换放进 Flutter 的 VT 解析器——`cud1=\n` 是
terminfo 的标准行为，全局改写会破坏有 PTY 时 curses 程序的定位。

此外每个 chroot turn / 终端命令结束后，App 会调 `RootExec.unmountJail()` 清掉这次留下的
挂载；终端和对话可能并发，所以用 `chrootBegin()/chrootEnd()` 计数，只要还有别的 chroot
活着就不摘（否则会把另一个会话的 workspace/home 挂载抽走）。`deleteJail` 则无条件清扫，
因为它本来就要删整棵树。

## 5. 执行路径与降级

`EngineManager.probeRoot()` 决定 `rootGranted` / `chrootAvailable`（后者是
`busybox chroot <jail> /bin/sh -c 'exit 0'` 的探测结果，按 jail 路径缓存），`ClaudeEngine`
据此选路径。设置页显示的启动方式就是下面这些名字：

1. **PRoot（免 root）**（无 root，默认）
   `exec libproot.so -0 -r <filesDir jail> -w /work … /bin/sh /root/.claudroid-turn.sh <args>`

   包装脚本只做两件事：把 `$$` 写到 `/root/turn-<n>.pid`，然后 `exec` CLI。PRoot 的
   `--kill-on-exit` 负责正常清场，pid 文件则保证「停止」在极端情况下也能击中真正的 CLI。

   直接 exec CLI，不要把 glibc loader 当程序参数传：PRoot 已经用 `PROOT_LOADER`
   解析二进制的 `PT_INTERP`；再手动启动 loader 会与它抢 `0x200000` 固定映射，报
   `Not a valid dynamic program`（x86_64 的 ET_EXEC CLI 必现）。
2. **root + chroot**（有 root 且 busybox 提供 `chroot(1)`，能力最全）
   `su -c "sh turn.sh"` → bind 挂载 → `busybox chroot <jail> /opt/claude/<ver>/claude …`。
   直接 exec 二进制：它的 `PT_INTERP` 指向 jail 内的 glibc 加载器，不需要额外的解释器参数。
3. **PRoot（root）**（有 root，但设备没有 `chroot(1)`——toybox 不提供）
   同样 `su -c`，但执行的是 PRoot 的 argv：容器照旧是 `/data/adb/claudroid`，只是多一层
   ptrace。Debian rootfs 里没有 busybox，所以不能用「jail 自带的 busybox」兜底。
4. **root（加载器直启）**（有 root、无 chroot，且 APK 没打包 PRoot）
   `su -c "exec <jail>/lib/ld-linux-aarch64.so.1 --inhibit-cache --library-path <jail>/usr/lib/aarch64-linux-gnu:<jail>/usr/lib:<jail>/lib <jail>/opt/claude/<ver>/claude …"`
   ——这里才需要显式指定加载器和库路径，因为宿主是 Android 的 bionic，glibc 的默认搜索路径
   属于宿主而不是容器。代价：没有 `/etc/resolv.conf`、没有 jail 的 bind 挂载，DNS 可能不通。
5. **应用目录直启**（最后的兜底）
   targetSdk 28 下允许执行，但部分 ROM 仍可能拒绝；保留它用于诊断。

设置页会显示实际运行方式（`PRoot（免 root）` / `PRoot（root）` / `root + chroot` /
`root（加载器直启）` / `应用目录直启`）、PRoot 组件是否打包、root 授权与 chroot 状态，
不静默降级。`EngineManager.startIssue()` 会在每轮开始前给出可操作的错误信息
（未安装、装在 root 目录但没授权、选了 Root 但没 root、PRoot 组件缺失），
而不是让子进程直接崩掉。自检跑 `claude --version` 时走完全相同的路径；chroot 自检前后
会 `unmountJail()`，避免把探测用的 bind 挂载留给下一次启动。

## 6. 升级链路

```
registry.npmmirror.com/@anthropic-ai/claude-code/latest               → 版本号
registry.npmmirror.com/@anthropic-ai/claude-code-linux-arm64/<ver>    → tarball + integrity
（以上任一请求失败都自动改走 registry.npmjs.org；全部失败才报错）
        ↓ 下载（进度回调到 UI，支持断点续传与 3 次重试）
sha512 与 integrity 比对，不一致立即删除缓存并报错
        ↓ 自研 TarGz 抽取 package/claude（有单测 + 真实 158 MB 包集成测试）
<jail>.new ← CLI 解包 / 复制（同目录 rename，复制后校验字节数）
        ↓ 同一 rootfs + 同一 digest：只换 CLI（upgradeInPlace）
        ↓ rootfs 变了 / 工具缺了 / 是旧 Alpine 安装：整树重建
apt 装工具 + verify（debian_version、bash、git、CLI > 100 MB）
        ↓ 换位：<jail> → <jail>.old，<jail>.new → <jail>，失败则回滚
        ↓ 写入 app 侧 install.json（版本 / jail 路径 / rootfs 版本 / digest / 模式）
        ↓ 删除 .old 与旧 CLI 版本目录
下次 turn 即生效
```

设置页有可用更新时走 `engine.updateCli`，显式只替换 `/opt/claude/<version>/claude`；
容器不健康、引擎模式不一致或内置 rootfs 摘要已变化时拒绝，并引导用户点「重装 / 修复容器
（完整）」走上面的整树重建。

rootfs 本身也走 OCI：`library/debian:13`，digest 钉死在 `Registry.kt`
（arm64 `sha256:23b69c48…` 49,778,604 B；amd64 `sha256:a6dd1c05…` 49,412,508 B）。
先试 Docker Hub，失败再试 DaoCloud 镜像 `docker.m.daocloud.io`；两边的 token 端点与
`service` 值不同，blob 都是 307 到签名 URL，重取时**不带 `Authorization`**（S3 会拒绝
双重认证）。字节一律按同一个 sha256 校验，镜像换不了内容。本地缓存的 blob 每次复用前
重新算 hash，坏文件直接删掉重下。

上游发版即生效，没有硬编码版本号。旧版 Alpine 安装（`install.json` 里 `rootfsVersion`
为空）会被 `verify()` 判为不健康，从而触发整树重装——这就是迁移路径。

## 7. stream-json → UI 事件

用真 CLI（2.1.318）跑本地假端点（`tools/mock-anthropic.mjs`）抓到的帧：

```json
{"type":"system","subtype":"init","session_id":"…","tools":[…],"model":"…"}
{"type":"stream_event","event":{"type":"message_start","message":{"id":"msg_1"}}}
{"type":"stream_event","event":{"type":"content_block_delta","delta":{"type":"text_delta","text":"Hello …"}}}
{"type":"assistant","message":{"content":[{"type":"tool_use","id":"toolu_01","name":"Bash","input":{…}}]}}
{"type":"user","message":{"content":[{"type":"tool_result","tool_use_id":"toolu_01","content":"…","is_error":false}]}}
{"type":"result","subtype":"success","total_cost_usd":0.000688,"duration_ms":106,"num_turns":2,"result":"…"}
```

两个容易踩的点，单测都覆盖了：

- `assistant` 事件在流式模式下**会再发一次整条消息**。只认 `text_delta`、只从 `assistant`
  取 `tool_use`，否则文本会重复两遍。
- 若某版本没给 partial 消息（没有 `stream_event`），必须用 `assistant` 里的 text 兜底，
  否则界面空白。解析器用 `sawDelta` 标记处理。
- Task/Agent 子代理的帧带 `parent_tool_use_id`（lead 自己的帧为 `null`）。这些文本、
  工具调用和工具结果属于子代理卡片，不能并入 lead 的回复；`StreamParser` 直接丢弃
  非空 `parent_tool_use_id` 的帧，lead 的 `tool_result` 仍会关闭 Agent 卡片。

UI 侧不做逐 token 的整表替换：`ChatController` 用 `MutableStateFlow<List<ChatMessage>>` +
按消息 id 的局部更新，块级合并（连续 `TextDelta` 追加到同一个 `Block.Text`）。

一个 turn 运行期间用户仍可发送消息：`ChatController` 把消息放进有界 FIFO，当前 CLI
进程退出后按 `--resume` 串行发送。同一会话不能并发 resume，所以排队发生在客户端，而不是
再开一个进程；停止 / 清空会话会丢弃未发送的排队消息。

## 8. 真机上第一次跑不起来时怎么查

设置页有**自检**（跑 `claude --version`，走完全相同的启动路径）和**引擎日志**。
若自检失败，按顺序手工确认（`adb shell` → `su`）：

```sh
R=/data/adb/claudroid

# 1. 容器齐了吗（Debian 标记 + bash + git + CLI）
ls -l $R/etc/debian_version $R/bin/bash $R/usr/bin/git $R/opt/claude/*/
ls -l $R/lib/ld-linux-aarch64.so.1 $R/usr/lib/aarch64-linux-gnu/libc.so.6

# 2. chroot 能不能起（Debian rootfs 里没有 busybox，用 /bin/sh 探）
/data/adb/magisk/busybox chroot $R /bin/sh -c 'exit 0'

# 3. 直接 exec CLI（PT_INTERP 指向 jail 内 glibc，不需要套加载器）
/data/adb/magisk/busybox chroot $R /opt/claude/*/claude --version

# 4. 不经 chroot 的加载器直启（降级路径才需要显式 loader + library-path）
$R/lib/ld-linux-aarch64.so.1 --inhibit-cache \
  --library-path $R/usr/lib/aarch64-linux-gnu:$R/usr/lib:$R/lib \
  $R/opt/claude/*/claude --version

# 5. 容器工具与 apt 是否可用（DNS 不通时 apt 会先失败）
/data/adb/magisk/busybox chroot $R /bin/bash -lc 'git --version; curl -sI http://deb.debian.org >/dev/null && echo NET_OK'

# 6. 设备上有哪些 su / busybox
ls -l /data/adb/magisk/busybox /system/bin/su /debug_ramdisk/su 2>/dev/null
```

删容器之前先看挂载（这是事故的那一步）：`cat /proc/mounts | grep "$R"`，正常应该是空的。
非空就别手工 `rm -rf`，让 App 的卸载（`RootExec.deleteJail`）先 umount 再删。

无 root / PRoot 模式（debug 包可用 `run-as` 进入应用目录）：

```sh
adb shell run-as app.claudroid ls -l files/engine/jail/etc/debian_version \
  files/engine/jail/bin/bash files/engine/jail/opt/claude
adb shell run-as app.claudroid sh -c 'LD_LIBRARY_PATH=$PWD/../lib \
  PROOT_LOADER=$PWD/../lib/libproot-loader.so PROOT_TMP_DIR=$PWD/../cache/proot-tmp \
  files/engine/jail/../lib/libproot.so ...'   # 直接用 App 内自检更省事
```

| 现象 | 原因 / 处理 |
| --- | --- |
| `proot 组件缺失` | APK 构建时跳过了 `tools/fetch-proot.py`（或 `-PskipProot`），用正式产物 |
| `libtalloc.so not found` | `LD_LIBRARY_PATH` 没有指向 `nativeLibraryDir`；`ProotRunner` 会设置 |
| PRoot 下命令全部 `Permission denied` | SELinux 拦截 ptrace：确认 `PROOT_NO_SECCOMP=1`，或改用 root 模式 |
| PRoot 启动后立刻 `killed` / 无输出 | 检查 nativeLibraryDir 里的 `libproot.so` 是否被 strip/压缩坏，重装 APK |
| `Permission denied` 执行 CLI | SELinux/W^X：确认 `targetSdk=28`；root 模式确认 jail 在 `/data/adb` |
| `not executable: 64-bit ELF` / `Exec format error` | 架构不符或文件解坏了，重装 |
| `No such file or directory`（文件确实在） | 加载器缺失或路径不对：`PT_INTERP` 要求 jail 内有 `/lib/ld-linux-aarch64.so.1`；先查 `ls -l $R/lib/ld-linux-*`，缺了就是 rootfs 没解全 |
| `chroot: can't change root` | 设备缺 `chroot(1)`（toybox 不提供）：App 会自动降级为 `su` 下跑 PRoot，再不行才用加载器直启 |
| apt 报 `_apt ... Permission denied` | PRoot 把 app uid 当 uid 0，`APT::Sandbox::User` 必须是 root（`etc/apt/apt.conf.d/99claudroid`） |
| apt 报 `Temporary failure resolving` | 容器 DNS 不通：PRoot 会写入当前网络 DNS；root 模式检查 `$R/etc/resolv.conf`，或把 Base URL 改成 IP |
| 重装后提示「旧安装仍可用」/ `.new` 残留 | 新树校验失败，换位没有执行；`install.json` 仍指向旧 jail。磁盘空间要 ≥ 1.2 GB（升级 ≥ 700 MB） |
| `--dangerously-skip-permissions cannot be used with root/sudo privileges` | 官方在 uid 0 下禁止「完全放行」。App 会注入 `IS_SANDBOX=1`；若仍出现，把权限模式改成「默认（只读）」或「只读规划」 |
| TLS 证书错误 | `ca-certificates` 没装好（`apt-get install ca-certificates`），或网关走 http |
| `[claude-code:unrecognized_model]` 警告 | 正常：网关的模型名不在官方白名单里，不影响使用 |

## 9. 为什么没有 MCP 桥接 root

最初设计是"CLI 以普通 uid 跑，通过本地 MCP server 把 `root_sh` 工具转给 App 执行"。
实现过程中发现不必要：既然用户本来就给 root，让**整个 CLI 进程就是 root** 更简单，
CLI 自带的 Bash 工具直接拥有权限，刷模块用标准 `magisk --install-module`，
少一层协议、少一个 Node 依赖（而 2.x 根本没有 Node 可用）。

代价是没有"工具调用逐条批准"的界面。需要控制感时用 `--permission-mode manual`，
CLI 会自己拒绝未批准的工具并把结果回给模型。

## 9.1 root 与 bypassPermissions 的官方限制

Claude Code 在 Linux 上有一条硬规则：**uid 0 时拒绝「完全放行」模式**，报
`--dangerously-skip-permissions cannot be used with root/sudo privileges`。

我们的设计是"整个 CLI 以 root 跑"，正好撞上这条。上游给的开关是环境变量 `IS_SANDBOX=1`
（见 claude-code issue #3490 / #9184，维护者确认但未写进文档），App 里无条件注入。
这不是绕过安全模型，而是把它对齐到"容器内 root"这个官方认可的场景。

如果哪天上游删掉这个开关，备选方案是：CLI 以普通 uid 运行，只在 Bash 工具的 PATH 前面放一个
`bash` 包装脚本，内部 `exec su -c "$*"` —— 这样 CLI 拿不到 root 身份，但每条命令仍然是 root。

## 9.2 Auto 模型、Auto 权限与功能开关

Claude Code 官方没有 `--model auto`。设置里的「CLI 默认（不指定模型）」是 App 层语义：
**不传 `--model`、也不写 `ANTHROPIC_MODEL`**，让 CLI 用自身版本/账号的默认模型。这样新版本
默认模型变化时 App 不需要跟着改；具体档位仍然通过 `--model <tier>` + `ANTHROPIC_DEFAULT_*_MODEL` 映射。
Magpie 路由组（如 `auto/dfmodel[1m]`）走另一条路：「默认 / 路由组」把模型字段原样透传给
`--model`，由网关混合调度，App 不做自动路由。

`--permission-mode auto` 是官方权限模式，需要分类器模型；`CLAUDE_CODE_AUTO_MODE_MODEL`
只影响分类器，不是主模型。CLI 2.1.319 起，走网关或自定义端点的会话用不了**服务端**安全
审查，需要审查的操作会被直接拒绝（`Auto mode is unavailable: its safety check does not
run for this session`）。本 App 总是把 CLI 指向用户配置的网关或本机 OpenAI 代理，因此
`EngineEnv.applyAutoMode` 在 AUTO 模式下注入 `CLAUDE_CODE_AUTO_MODE_SERVER=0`，改用 CLI
内置分类器；分类器请求走当前端点，可用 `autoModeModel` 指定模型。`extraEnv` 最后合并，
用户显式写 `=1` 仍可覆盖。

实验开关直接映射为环境变量（`extraEnv` 最后合并，用户手写值优先）：

| 设置 | 环境变量 |
| --- | --- |
| Agent teams | `CLAUDE_CODE_EXPERIMENTAL_AGENT_TEAMS=1/0` |
| Workflows 关闭 | `CLAUDE_CODE_DISABLE_WORKFLOWS=1` |
| Auto memory 关闭 | `CLAUDE_CODE_DISABLE_AUTO_MEMORY=1` |
| 后台任务关闭 | `CLAUDE_CODE_DISABLE_BACKGROUND_TASKS=1` |
| 扩展思考关闭 | `CLAUDE_CODE_DISABLE_THINKING=1` |
| 子代理模型 | `CLAUDE_CODE_SUBAGENT_MODEL` |
| Auto 权限分类器 | `CLAUDE_CODE_AUTO_MODE_MODEL` |
| Auto 审查位置（AUTO 模式自动注入） | `CLAUDE_CODE_AUTO_MODE_SERVER=0` |
| 推理强度 | `--effort low/medium/high/xhigh/max`（Auto 不传） |

注意：非交互 `-p` 模式下 agent teams 的队友无法真正启动，开关只能保证 CLI 侧特性开启，
设置页需要如实标注「实验」。

## 10. OpenAI 兼容桥

Claude Code 只会说 Anthropic Messages 协议，所以"支持 OpenAI 接口"不能靠改 base URL，
必须做协议翻译。实现是一个跑在 127.0.0.1 随机端口的小 HTTP 服务（NanoHTTPD）：

- `POST /v1/messages` 进来 -> 转成 `/v1/chat/completions` 发出去；
- 流式返回的 OpenAI chunk 再翻译回 Anthropic 的 SSE 事件；
- `/v1/messages/count_tokens` 用字符数估算，避免 CLI 报错。

三个容易翻车的点，单测都覆盖了：

1. **tool_calls 是增量下发的**：第一个 chunk 才有 `id/name`，`arguments` 分多片到达。
   Anthropic 要求 `content_block_start(tool_use)` 必须带 name，所以状态机要等到 name 出现
   才开块，之后的 arguments 片段转成 `input_json_delta`；如果 arguments 比 name 先到，
   会先缓存再补发。
2. **tool_result 要变成独立的 `role:"tool"` 消息**，不能塞进 user 的 content 里。
3. **块索引必须连续**：文本块占 0 时，工具块就得是 1。

另外几条容易忽略但已修：

- 请求的 `stream` 必须原样转发。非流式请求被强制 `stream=true` 时，上游返回 SSE，
  代理却按 JSON 解析，表现为"非流式模式永远失败"。
- DeepSeek/OpenRouter 的 `reasoning_content` 映射成 Anthropic `thinking` 块，且必须排在
  文本之前；`finish_reason=length` 映射成 `max_tokens`，而不是 `end_turn`。
- 上游 401/403/429/400 要映射成对应的 Anthropic 错误状态，不能一律 500。
- 图片 base64 转成 OpenAI 的 `image_url` data URI；工具结果里的图片退化为文字占位。
- 本地端点没有 Key 时不要发 `Authorization: Bearer `（空 token 会被部分服务拒绝）。

真实 key 只存在代理内存里，CLI 拿到 `claudroid-local-proxy` 这个占位 token。

## 10.1 远程主机：bridge 守护进程

本地引擎之外，还可以把执行端放到另一台主机：主机安装 `bridge/` 里的
`claudroid-bridge`（Node 20+），手机通过 REST + SSE 驱动。UI、会话与消息持久化完全共用，
只把 `TurnBackend` 换掉：

```
ChatController → TurnBackend
                  ├─ LocalTurnBackend  → ClaudeEngine（PRoot / chroot）
                  └─ RemoteTurnBackend → RemoteHostManager → RemoteClient
                                          └─ POST /v1/turns + SSE /v1/events
主机：claudroid-bridge → @anthropic-ai/claude-agent-sdk → 主机自己的 Claude Code
                        └─ cloudflared（可选）
```

- **为什么是 REST + SSE**：Android 没有可用的 `java.net.http`，WebSocket 要么引入
  OkHttp 要么手写握手；SSE 用 `HttpURLConnection` 长读即可，Cloudflare Tunnel 原生透传。
  运行时依赖仍为 0。
- **复用 stream-json 解析**：daemon 把 Agent SDK 的 `system/init`、`stream_event`、
  `assistant`、`user`、`result` 原样放进 SSE 的 `cli` 帧，Kotlin 侧继续用同一个
  `StreamParser`，本地/远程的文本、思考与工具卡片行为一致。权限请求、turn 状态和
  隧道状态是 daemon 自己的事件类型。
- **重连**：daemon 为每个 turn 保留有界环形缓冲与单调 `seq`；SSE 断开后 App 带
  `since` 重放，序号缺口或 daemon 重启时用 `GET /v1/turns/{id}` 收敛为完成/失败，
  避免 UI 永久卡在 streaming。
- **供应商隔离**：远程 turn 的请求体不含任何手机侧 Key、Base URL、`extraEnv` 或代理；
  主机使用自己的 `claude login` / 环境变量 / 模型配置，手机端远程会话不提供模型切换。
- **权限**：`canUseTool` 生成 `permission` 帧，`EngineEvent.PermissionRequest` →
  `ChatEvent.Permission` → 聊天页确认卡片；超时、断连一律 deny。主机默认禁止
  `bypassPermissions`，需要显式配置。
- **凭据**：设备令牌由主机生成，daemon 只存 SHA-256；手机用 Android Keystore
  AES-GCM（`SecretBox`）加密后写入 `filesDir/hosts/hosts.json`，不进入 `hostsJson`、
  日志或备份。
- **隧道**：cloudflared 只能跑在主机侧（手机里的二进制无法反向连接别人的主机），
  daemon 负责启动与监督，App 只展示状态和公网地址；APK 不含 cloudflared。
- **并发**：远程支持同一设备多个 turn 并发（默认上限 4，`maxConcurrentTurns` 可配；
  客户端需在请求里带 `concurrent` 能力字段，同一 `resumeSessionId` 不能并发）。本地引擎
  仍是单 turn；备份、工作区切换与终端只要看到任意 turn 在跑就会拒绝。

协议、部署与安全模型见 [`REMOTE_HOST.md`](REMOTE_HOST.md) 与
[`BRIDGE_CONTRACT.md`](BRIDGE_CONTRACT.md) §6.9。

## 11. 还没做的

- 本地会话的逐条工具批准卡片（远程会话已支持；本地可用 `--permission-prompt-tool` +
  MCP 回调补上）
- 多助手 persona（"助手" = 一组 API / 模型 / 权限配置）
- 图片直接粘贴预览（目前只做文件引用）
- 真机覆盖：目前主要在 MuMu（x86_64）上验证，arm64 真机与不同 root 环境仍靠用户反馈
- PRoot 下的性能优化（大量小文件 I/O 目前受 ptrace 影响）
- 远程主机的单文件二进制分发；多台手机共用一个 daemon 时的全局并发配额（当前只有每设备上限）

## 12. CI/CD

```
PR:        ci.yml      → testDebugUnitTest + assembleDebug + debug APK artifact
                        → bridge: npm ci + npm test + npm run build
push main: release.yml → 版本 0.1.<run_number> + versionCode 1000+run
                        → testDebugUnitTest + assembleRelease
                        → claudroid-<ver>.apk + .sha256
                        → release-notes.sh 生成 notes
                        → gh release create/edit --target $GITHUB_SHA --latest
```

- `bridge/` 不参与 Android 构建、也不在 App 的发版路径里；daemon 的 npm 依赖只存在于主机侧。

- 工作流保留 `cancel-in-progress: false`（每次 push 都要发版，不能互相取消）。
- `versionCode` 用 `1000 + run_number`，保证覆盖安装时单调递增，也避开本地调试版本。
- 签名密钥只从 GitHub Secrets 读取；没有配置时 release APK 用 debug key 签名。
- `tools/fetch-proot.py` 在 CI 与本地构建时都会跑，缓存在 `.cache/proot` 和
  `app/src/main/jniLibs`，不提交仓库。

