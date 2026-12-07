# 引擎子系统

**范围**：PRoot / root chroot、jail 组装、Claude Code CLI 进程、stream-json 事件、安装与升级。

## 改之前必须知道（不可破坏）

- 官方 Claude Code 2.x 是 glibc 原生二进制；CLI 在 `/opt/claude/<version>/claude`，
  rootfs 校验 OCI sha256，npm 校验 `dist.integrity`（sha512）。
- `targetSdk` 必须保持 28；Android 10+ 对 `targetSdk >= 29` 禁止 exec 应用数据目录（W^X）。
- 免 root：Termux PRoot + loader + libtalloc + libandroid-shmem，`filesDir/engine/jail` 是 rootfs；
  `LD_LIBRARY_PATH` 指向 `nativeLibraryDir`。
- 有 root：`su` + busybox `chroot` 到 `/data/adb/claudroid`；bind `/dev`、`/dev/pts`、`/proc`、
  `/sys`、`/system`、`/data`、`/sdcard`，`/dev/pts` 必须单独 bind。
- 删除 jail 只走 `RootExec.deleteJail()`（先卸载 bind 再 `rm -rf`）；直接 `rm -rf` 已造成过数据清空。
- 每个 turn 一个进程，`--resume <session-id>` 续上下文；不要改成常驻 PTY。
- PRoot 组件由 `tools/fetch-proot.py` 构建期下载并改写 `libtalloc.so.2` 的 DT_NEEDED；
  不要提交 `jniLibs/`。

## 入口

- `app/src/main/java/app/claudroid/engine/`：`ClaudeEngine`、`ProotRunner`、`RootExec`、
  `TurnService`、`StreamParser`、`MountTable`、`Toolchain`。
- `app/src/main/java/app/claudroid/engine/openai/`：OpenAI 兼容桥（见 [proxy.md](proxy.md)）。
- `tools/fetch-proot.py`：构建期准备 PRoot 组件。

## 验证

- `~/bot/bin/wsl-gradle.sh testDebugUnitTest assembleDebug -Pandroid.newDsl=false`
- 真机项（PRoot 启动、chroot、DNS、root、升级）CI 覆盖不了；按 `AGENTS.md` §9 标注待真机验证。

## 深文档

- `docs/ARCHITECTURE.md` §2–9、§11；事故先看 `LESSONS.md` L01、L02、L10。
