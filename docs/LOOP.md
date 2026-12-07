# 自主维护循环（Loop）

> 借鉴 yetone 维护 magpie 的三循环做法，把「监听社媒」换成「监听飞书」。
> 本文是运行手册；运行时脚本在 `~/bot/loops`（不进仓库），仓库只保留规则、边界和人工夜审清单。

## 1. 目标与边界

**目标**：把「反馈 → 复现 → 修复 → CI → 发布 → 回复 → 沉淀」做成常驻闭环。

**人保留**：

- 产品判断：这个需求是否值得做、是否大部分用户用得上。
- 新功能、界面改动、UI/UX 审美。
- 真机验收：PRoot、chroot、DNS、root、安装升级。
- 营销与对外沟通。

**不是**：全自动软件工厂。没有 CI、测试和规则文档时，不要开自动修复；否则循环只会更快地放大错误。

## 2. 三个循环

| 循环 | 触发 | 职责 | 产出 |
| --- | --- | --- | --- |
| **Feishu 开发循环** | 飞书消息（事件驱动） | 处理发给机器人的需求 / bug / 状态 / 回滚指令 | 代码提交、飞书回复 |
| **Repo 维护循环** | 每 15 分钟检查一次 | GitHub issue、PR、CI 失败 | `loop/*` 分支 + PR、评论、飞书汇报 |
| **Janitor 夜间循环** | 每天一次（启动后或跨天后首次检查） | 巡检 CI/发布/工作树/运行环境、清理建议、LESSONS 候选 | 夜间报告 + LESSONS 候选 |

### 2.1 Feishu 开发循环

现有实现：`feishu_listen.py` → `~/bot/inbox/*.json` → `worker.sh` → `claude -p` → 回复。

- **监听范围**：发给机器人的消息（单聊，或群里 @机器人 / `/` 开头的命令），
  不是个人账号的全部消息。后者需要 user token，隐私风险高，不做。
- **白名单**：`FEISHU_ALLOW` 限制发送者 open_id；不在白名单的消息直接丢弃。
- **群聊 @ 过滤**：可在 `~/.config/feishu-bot/env` 设置 `FEISHU_BOT_NAME` 为机器人显示名；
  不设置时，白名单内发送者的任意 @ 都会触发。
- **长会话**：`worker.sh` 用 `--resume` 保持上下文；发「新会话」/`/new`/`/clear` 重置。
- **权限**：`--permission-mode auto`，不使用 `--dangerously-skip-permissions`。
- **提交**：操作者长期授权直接 commit + push `main`；push 前走 `push.sh` 加锁 + rebase。

### 2.2 Repo 维护循环

- **入口**：`~/bot/loops/repo/run.sh`，每 15 分钟一次。
- **先过 gate**：`gate-repo.sh` 只调用 `gh` 读取 open issues / PRs / 最近 CI run；
  没有新工作就直接退出，不启动模型，不烧 token。
- **工作树**：`~/project/claudroid-loops/repo`，独立 git worktree；不碰主 checkout。
- **分支**：每个任务 `loop/issue-<n>` / `loop/pr-<n>` / `loop/ci-<sha>`；
  推送后开 PR，**不直接推 main**。
- **处理范围**：
  - bug / 回归 / 构建失败 / 小修复 → 复现、修复、补测试、开 PR。
  - 新功能 / UI / 产品判断 → 回复「需要人工决策」，不实现。
  - 外部 PR → 逐行审查、跑测试、评论；是否合并看档位。
- **CI 门禁**：PR 必须 `ci.yml` 绿；`auto-merge` 档位也只合并低风险改动，
  协议 / 持久化 / 并发 / 安全相关一律等人工。

### 2.3 Janitor 夜间循环

- **入口**：`~/bot/loops/janitor/run.sh`，每天一次；`--force` 可手动补跑。
- **只读**：不改业务代码、不 commit、不 push、不删除用户消息/附件。
- **检查项**：
  - 最近 24h commits、CI 失败、发布/tag 异常。
  - 未处理 issue/PR、等待人工的事项。
  - 工作树是否干净、是否有未推送分支。
  - `~/bot/bin/wsl-gradle.sh testDebugUnitTest -Pandroid.newDsl=false` 轻量验证
    （最近 24h 没有 Kotlin/Flutter 改动可跳过）。
  - listener 近 24h 重连次数、worker 最后活动、`inbox/failed`、磁盘占用、tmux 窗口。
- **产出**：`~/bot/out/janitor-report.md`、`~/bot/out/lessons-proposal.md`，
  并通过 `notify.sh` 发到飞书。

## 3. 运行时布局

```
~/bot/
  feishu_listen.py / feishu_reply.py   # 飞书长连接 + 回复
  worker.sh / TICK.md                  # 飞书开发循环
  bin/wsl-gradle.sh                    # WSL → Windows Gradle
  win-flutter.sh                       # WSL → Windows Flutter
  notify_chat                          # 最后一次对话的 chat_id（listener 自动写）
  loops/
    bin/push.sh                        # 全局推送锁 + rebase
    bin/notify.sh                      # 发飞书
    bin/gate-repo.sh                   # repo 循环的廉价 gate
    bin/state.py                       # JSON 状态读写
    bin/prepare-worktree.sh            # 建/复用 git worktree
    prompts/repo.md
    prompts/janitor.md
    repo/run.sh
    janitor/run.sh
    start.sh / stop.sh / status.sh
    state/                             # 去重状态、快照、last-run（不进仓库）
  locks/                               # push.lock / repo-loop.lock / janitor-loop.lock
  logs/                                # listen / worker / repo-loop / janitor-loop
  out/                                 # 回复、夜间报告、LESSONS 候选

~/project/claudroid                   # 主 checkout，飞书循环在这里工作
~/project/claudroid-loops/repo        # repo 循环的独立 worktree
~/project/claudroid-loops/janitor     # janitor 循环的独立 worktree
```

**为什么用 worktree**：两个会话不能共享同一个 checkout，否则会抢 git index、构建目录和
Gradle 缓存。飞书循环留在主 checkout；repo / janitor 各用独立 worktree。推送仍然串行，
统一走 `push.sh`。

## 4. 自动化档位

`LOOP_AUTONOMY` 控制 repo 循环：

| 档位 | 行为 |
| --- | --- |
| `observe` | 只分类、评论、发飞书；不改代码、不建 PR |
| `pr` | bug/小修复 → 分支 + PR；不合并；新功能/UI 仍等人工 |
| `auto-merge` | 在 `pr` 基础上，低风险 PR 且 CI 绿 → squash merge；高风险仍等人工 |

`start.sh` 当前默认 `observe`（第一周）。稳定后用 `LOOP_AUTONOMY=pr` 重启 repo 窗口；
`auto-merge` 至少观察一周后再考虑。

**上线节奏**：

1. 第 1 周 `observe`：只监控 + 汇报，跑一两个真实事件，确认不误提交、不抢锁。
2. 第 2 周 `pr`：开自动修复 + PR，人工夜审合并。
3. 第 3 周后再考虑 `auto-merge`，且只对低风险改动。

不要一上来三循环全自动推 main。

## 5. 硬性门禁

- **CI**：红灯不许合并、不许发版；`main` 的 `release.yml` 失败先修/回滚。
- **推送**：所有推送走 `push.sh`（`flock` + `fetch` + `rebase`）；禁止 force push。
- **分支**：repo / janitor 只推 `loop/*`；飞书循环才允许直接推 `main`。
- **提交内容**：禁止 `git add -A` / `git add .`；不得提交 `attachments/`、APK、`jniLibs/`、
  `release-notes.md`、循环 state/日志、任何密钥。
- **真机项**：PRoot/chroot/DNS/权限/安装升级 CI 覆盖不了，只能报告
  「构建与单测通过 / MuMu 冒烟通过」；真机行为标「待人工真机验证」。
- **规则沉淀**：循环只能写 LESSONS 候选，由人工确认后合入 `LESSONS.md`。
- **新功能/UI**：默认等人工，不在维护循环里自动实现。

## 6. 人工夜审（10–30 分钟）

每晚一次，按顺序看：

1. `git log --oneline --since=24.hours`：当天提交是否符合预期。
2. `gh run list --limit 10`：CI / 发版是否绿；失败原因。
3. `gh pr list`：循环开的 PR 是否只改了该改的文件，测试是否足够。
4. 飞书夜间报告：需要人工决策的新功能 / UI / 真机验证项。
5. `~/bot/out/lessons-proposal.md`：确认后追加到 `LESSONS.md`。
6. `~/bot/inbox/failed/`：失败消息是否需要重跑。
7. listener 健康：近 24h 重连次数是否异常。

夜审只做低频、高杠杆的判断；不要逐行重审所有机械改动。

## 7. 启停与状态

```bash
bash ~/bot/loops/start.sh      # 启动 listen / feishu / repo / janitor 四个窗口（detach）
bash ~/bot/loops/status.sh     # 看窗口、进程、日志、CI、worktree
bash ~/bot/loops/stop.sh       # 停止整个 bot tmux session

# 改自动化档位后要重启 repo 窗口（start.sh 不会替换已存在的窗口）
tmux kill-window -t bot:repo
LOOP_AUTONOMY=pr bash ~/bot/loops/start.sh

# 手动补跑
LOOP_AUTONOMY=observe bash ~/bot/loops/repo/run.sh
bash ~/bot/loops/janitor/run.sh --force
```

日志：

- `~/bot/logs/listen.log`：飞书长连接。
- `~/bot/logs/worker.log`：飞书开发循环。
- `~/bot/logs/repo-loop.log`：repo 循环。
- `~/bot/logs/janitor-loop.log`：夜间循环。

## 8. 与 yetone 原版的差异

| yetone / magpie | claudroid |
| --- | --- |
| 监听 X / Discord | 监听飞书机器人消息 |
| 三端 Mac/Win/Linux VM 复现 | Android VM（MuMu，`android-use` 语义树）/ 真机 + CI 构建；真机项人工验收 |
| 三个 `/loop` 并行、各自 checkout | 事件驱动 + 定时 gate；worktree 隔离，推送串行 |
| 便宜分类模型过滤社媒噪音 | 飞书量小，不需要分类模型；gate 用 `gh` 廉价判断 |
| 自动发版 | CI 在 push main 时自动发版；repo 循环只开 PR |

## 9. 故障排查

- **gate 一直说没工作**：看 `~/bot/loops/state/repo-state.json` 是否把 issue/PR 的
  `updatedAt` 记成了最新；必要时删除对应 key 重试。
- **push 被拒绝**：`push.sh` 会先 rebase；冲突时停下来人工处理，不要 force push。
- **worktree 脏**：repo 循环会跳过并飞书提醒；先人工看 `git status`，不要直接 reset。
- **构建失败**：先确认 `~/bot/bin/wsl-gradle.sh` 存在、`cmd.exe` 可用、`local.properties`
  已复制到 worktree、`FLUTTER_PROJECT=... ~/bot/win-flutter.sh pub get` 已生成
  `flutter/.android/Flutter`。
- **Android VM 未连接**：`adb devices -l` / `~/project/android-use/bin/android-use devices`
  确认 MuMu（常用 `127.0.0.1:5555`）；没有设备就注明未做 UI 冒烟，不要假装验证。
- **listener 频繁重连**：检查 Clash / fake-ip / `FEISHU_WS_PROXY`；`start_listener.sh`
  会自动重启，不要手动反复重启。
- **飞书没有通知**：确认 `~/bot/notify_chat` 存在且是最近会话的 chat_id；给机器人发一条
  消息会自动刷新。

## 10. 与 AGENTS.md 的关系

- `AGENTS.md` 是仓库唯一开发规范；本文只描述循环的运行方式，冲突时以 `AGENTS.md` 为准。
- 循环 Agent 必须先读 `AGENTS.md`、`CLAUDE.md`、`LESSONS.md`。
- 循环产生的提交同样遵守 `AGENTS.md` §4 的 commit message 规范。
