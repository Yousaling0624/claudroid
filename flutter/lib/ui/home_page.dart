import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:prism_ui/icons/icons.dart';
import 'package:prism_ui/prism_ui.dart';

import '../bridge/api.dart';
import '../models/models.dart';
import '../models/remote.dart';
import 'attachments.dart';
import 'claude_dir_dialog.dart';
import 'composer.dart';
import 'fold.dart';
import 'glyphs.dart';
import 'layout.dart';
import 'model_menu.dart';
import 'organic_halo.dart';
import 'palette.dart';
import 'permission_menu.dart';
import 'remote_host_picker.dart';
import 'scaffold_bar.dart';
import 'settings/settings_destination.dart';
import 'settings/settings_labels.dart';
import 'time_format.dart';
import 'typography.dart';
import 'workspace_switcher.dart';

/// The landing page, mirroring `ui/home/HomeScreen.kt`: a floating bar with the
/// model capsule, the greeting, live AI suggestions, and one composer. Sending
/// here is handed to the shell, which creates the session and opens it.
class HomePage extends StatefulWidget {
  const HomePage({
    super.key,
    required this.bridge,
    required this.settings,
    required this.labels,
    required this.engine,
    required this.hosts,
    required this.homeEpoch,
    required this.sessions,
    required this.onOpenSession,
    required this.onSelectHost,
    required this.onOpenDrawer,
    required this.onOpenSettings,
    required this.onOpenRemoteHost,
    required this.onAddRemoteHost,
    required this.onOpenWorkspace,
    required this.onNewChat,
    required this.onSend,
    required this.onUpdateSettings,
    required this.onToast,
    this.notice,
  });

  final Bridge bridge;
  final AppSettings settings;
  final ModelLabels labels;
  final EngineState engine;
  final RemoteHostsState hosts;

  /// Bumped whenever "new chat" is pressed; suggestions are regenerated and the
  /// draft is dropped, the same reset the Compose `resetKey` performs.
  final int homeEpoch;

  /// Most recent conversations, used for the "continue" card.
  final List<ChatSession> sessions;
  final ValueChanged<String> onOpenSession;

  /// Persists the chosen host as the app-wide current host. `null` is local.
  final Future<void> Function(String? hostId) onSelectHost;
  final VoidCallback onOpenDrawer;
  final ValueChanged<SettingsDestination> onOpenSettings;

  /// Opens the settings page for one paired host, without leaving the picker
  /// flow through the settings root first.
  final void Function(String hostId) onOpenRemoteHost;

  /// Opens the pairing page; a non-null result becomes the selected host.
  final Future<RemoteHost?> Function() onAddRemoteHost;
  final VoidCallback onOpenWorkspace;
  final VoidCallback onNewChat;

  /// Creates the session, sends [text], and switches to it. `true` means the
  /// host accepted the turn and the draft can be cleared. [hostId] binds the
  /// new conversation to a remote daemon; `null` runs locally.
  final Future<bool> Function(
    String text, {
    String? hostId,
    String? remoteCwd,
  }) onSend;
  final Future<void> Function(Map<String, dynamic> patch) onUpdateSettings;
  final void Function(String text, {bool isError}) onToast;
  final String? notice;

  @override
  State<HomePage> createState() => _HomePageState();
}

class _HomePageState extends State<HomePage> {
  final TextEditingController _input = TextEditingController();
  final FocusNode _inputFocus = FocusNode();
  final GlobalKey<ChatComposerState> _composerKey = GlobalKey<ChatComposerState>();

  List<String> _suggestions = const [];
  bool _sending = false;
  int _suggestionGeneration = 0;

  /// Null means the local engine. A remote choice also carries an optional
  /// host-side working directory; null there falls back to the host default.
  String? _hostId;
  String? _remoteCwd;

  /// While the `/` palette is open the suggestions, engine hint and host pills
  /// fold away, leaving the list as much room as possible above the keyboard.
  bool _paletteOpen = false;

  /// Once the user picks a host explicitly, a late `hosts` event must not
  /// replace that choice with the default host.
  bool _hostTouched = false;

  /// A host just returned by the pairing flow. The global `hosts` state can
  /// lag that result by one event; until [widget.hosts] contains it, the
  /// "selection disappeared" guard must not clear it.
  String? _pendingHostId;

  RemoteHost? get _host => widget.hosts.byId(_hostId);

  @override
  void initState() {
    super.initState();
    _resetHostSelection();
    _loadSuggestions();
  }

  @override
  void didUpdateWidget(covariant HomePage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.homeEpoch != widget.homeEpoch) {
      _input.clear();
      _resetHostSelection();
      _loadSuggestions();
    } else if (oldWidget.hosts != widget.hosts) {
      final pending = _pendingHostId;
      if (pending != null) {
        if (widget.hosts.byId(pending) != null) {
          _pendingHostId = null;
        } else if (oldWidget.hosts.byId(pending) == null) {
          // Still the snapshot from before the pairing result landed; keep
          // the new selection instead of treating it as deleted.
          return;
        } else {
          // It was visible in the previous snapshot and is now gone: the
          // normal "selected host disappeared" path below should clear it.
          _pendingHostId = null;
        }
      }
      // The current host is persisted globally; follow it whenever it changes
      // so the home page cannot keep a stale per-draft selection.
      if (oldWidget.hosts.defaultHostId != widget.hosts.defaultHostId) {
        _hostTouched = false;
        _hostId = widget.hosts.defaultHostId;
        _remoteCwd = null;
        return;
      }
      final selected = _host;
      if (_hostId != null && selected == null) {
        _hostId = null;
        _remoteCwd = null;
      } else if (_hostId == null &&
          !_hostTouched &&
          widget.hosts.defaultHostId != null) {
        _hostId = widget.hosts.defaultHostId;
      }
    }
  }

  void _resetHostSelection() {
    _hostTouched = false;
    _pendingHostId = null;
    _hostId = widget.hosts.defaultHostId;
    _remoteCwd = null;
  }

  ChatSession? get _recentSession {
    ChatSession? latest;
    for (final session in widget.sessions) {
      if (!session.hasContent) continue;
      if (latest == null || session.updatedAt > latest.updatedAt) {
        latest = session;
      }
    }
    return latest;
  }

  @override
  void dispose() {
    _input.dispose();
    _inputFocus.dispose();
    super.dispose();
  }

  Future<void> _loadSuggestions() async {
    final generation = ++_suggestionGeneration;
    // Clear the previous set so a new chat never shows prompts written for the
    // conversation that just closed. There is no loading placeholder: a lone
    // skeleton pill at the composer reads as a broken field, so the strip is
    // simply absent until real suggestions land.
    if (_suggestions.isNotEmpty && mounted) {
      setState(() => _suggestions = const []);
    }
    try {
      final items = await widget.bridge.suggestions(count: 3);
      if (!mounted || generation != _suggestionGeneration) return;
      setState(() => _suggestions = items);
    } catch (_) {
      // Suggestions are decorative; a failed generation hides the strip.
    }
  }

  Future<void> _submit() async {
    final composer = _composerKey.currentState;
    final paths = composer?.attachments ?? const <String>[];
    final text = _input.text.trim();
    if ((text.isEmpty && paths.isEmpty) || _sending) {
      return;
    }
    setState(() => _sending = true);
    final accepted = await widget.onSend(
      composeChatPrompt(text, paths),
      hostId: _host?.id,
      remoteCwd: _host == null ? null : _remoteCwd,
    );
    if (!mounted) return;
    setState(() => _sending = false);
    if (accepted) {
      _input.clear();
      composer?.clearAttachments();
    }
  }

  void _patch(Map<String, dynamic> patch) {
    unawaited(widget.onUpdateSettings(patch));
  }

  /// Picks the directory Claude Code runs in; applied by the host on the next
  /// turn, so no new conversation or engine restart is needed.
  Future<void> _chooseClaudeDir() async {
    if (_host != null) {
      await _chooseRemoteCwd();
      return;
    }
    final current = widget.settings.str('claudeWorkDir');
    final chosen = await showClaudeDirDialog(
      context,
      bridge: widget.bridge,
      current: current,
      onToast: widget.onToast,
    );
    if (chosen == null || !mounted) return;
    if (claudeDirLabel(chosen) == claudeDirLabel(current)) {
      widget.onToast('未变');
      return;
    }
    _patch({'claudeWorkDir': chosen});
    widget.onToast(
      chosen.isEmpty
          ? 'Claude 工作目录已重置为 /work（工作区根目录）'
          : 'Claude 工作目录已切换到 ${claudeDirLabel(chosen)}',
    );
  }

  Future<void> _chooseHost() async {
    final choice = await showRemoteHostPicker(
      context,
      hosts: widget.hosts,
      currentHostId: _hostId,
    );
    if (choice == null || !mounted) return;
    switch (choice.intent) {
      case RemoteHostPickerIntent.configureLocal:
        widget.onOpenSettings(SettingsDestination.engine);
      case RemoteHostPickerIntent.configureHost:
        final hostId = choice.hostId;
        if (hostId != null) widget.onOpenRemoteHost(hostId);
      case RemoteHostPickerIntent.addHost:
        final host = await widget.onAddRemoteHost();
        if (host == null || !mounted) return;
        setState(() {
          _hostTouched = true;
          _hostId = host.id;
          _pendingHostId = host.id;
          _remoteCwd = null;
        });
        await widget.onSelectHost(host.id);
        widget.onToast('已添加并切换到「${host.displayName}」');
      case null:
        setState(() {
          _hostTouched = true;
          _pendingHostId = null;
          _hostId = choice.hostId;
          _remoteCwd = null;
        });
        await widget.onSelectHost(choice.hostId);
    }
  }

  Future<void> _chooseRemoteCwd() async {
    final host = _host;
    if (host == null) return;
    final chosen = await showRemoteDirectoryPicker(
      context,
      bridge: widget.bridge,
      host: host,
      initialPath: _remoteCwd ?? host.defaultCwd,
      onToast: widget.onToast,
    );
    if (chosen == null || !mounted) return;
    setState(() => _remoteCwd = chosen);
    widget.onToast('远程工作目录：$chosen');
  }

  String get _remoteCwdLabel {
    final host = _host;
    if (host == null) return '';
    final path = _remoteCwd ?? host.defaultCwd;
    if (path.isEmpty) return '主机默认目录';
    final trimmed = path.endsWith('/')
        ? path.substring(0, path.length - 1)
        : path;
    final name = trimmed.substring(trimmed.lastIndexOf('/') + 1);
    return name.isEmpty ? path : name;
  }

  List<SlashAction> _slashActions() => [
        SlashAction(
          command: 'new',
          label: '新对话',
          glyph: AppGlyphs.plus,
          onPressed: widget.onNewChat,
        ),
        SlashAction(
          command: 'model',
          label: '切换模型',
          glyph: AppGlyphs.sparkle,
          onPressed: () => showModelTierDialog(
            context,
            settings: widget.settings,
            onPatch: _patch,
            onOpenSettings: () =>
                widget.onOpenSettings(SettingsDestination.serviceModels),
          ),
        ),
        SlashAction(
          command: 'plan',
          label: '规划模式（只读）',
          glyph: AppGlyphs.checklist,
          onPressed: () {
            if (widget.settings.str('permissionMode', 'BYPASS') == 'PLAN') {
              widget.onToast('当前已经是只读规划模式');
              return;
            }
            _patch({'permissionMode': 'PLAN'});
            widget.onToast('已切换到只读规划；用 /permissions 更换模式');
          },
        ),
        SlashAction(
          command: 'permissions',
          label: '权限模式',
          glyph: AppGlyphs.key,
          onPressed: () => showPermissionModeDialog(
            context,
            current: widget.settings.str('permissionMode', 'BYPASS'),
            onPatch: _patch,
          ),
        ),
        SlashAction(
          command: 'attach',
          label: '添加附件',
          glyph: AppGlyphs.attachment,
          onPressed: () => _composerKey.currentState?.pickAttachments(),
        ),
        SlashAction(
          command: 'workspace',
          label: '工作区',
          glyph: AppGlyphs.folder,
          onPressed: widget.onOpenWorkspace,
        ),
        SlashAction(
          command: 'switch',
          label: '切换工作区',
          glyph: AppGlyphs.folder,
          onPressed: () => showWorkspaceSwitcher(
            context,
            bridge: widget.bridge,
            onToast: widget.onToast,
          ),
        ),
        SlashAction(
          command: 'host',
          label: '选择执行主机',
          glyph: AppGlyphs.plug,
          onPressed: _chooseHost,
        ),
        SlashAction(
          command: 'cwd',
          label: 'Claude 工作目录',
          glyph: AppGlyphs.folder,
          onPressed: _chooseClaudeDir,
        ),
        SlashAction(
          command: 'settings',
          label: '设置',
          glyph: AppGlyphs.settings,
          onPressed: () => widget.onOpenSettings(SettingsDestination.root),
        ),
        SlashAction(
          command: 'help',
          label: '命令帮助',
          glyph: AppGlyphs.sliders,
          onPressed: () => showSlashHelpDialog(context, _slashActions()),
        ),
      ];

  @override
  Widget build(BuildContext context) {
    return PrismScaffold(
      bar: ClaudroidBar(
        isCompact: context.isInCompactSheet,
        listenable: _neverBar,
        loading: _neverLoading,
        leading: (context) => IconButton(
          onPressed: widget.onOpenDrawer,
          icon: const GlyphIcon(AppGlyphs.menu),
          tooltip: '会话',
        ),
        title: (context) => const Text('Claudroid'),
        actions: [
          if (_host == null)
            (context) => ModelTierButton(
              labels: widget.labels,
              settings: widget.settings,
              onPatch: _patch,
              onOpenSettings: () =>
                  widget.onOpenSettings(SettingsDestination.serviceModels),
            )
          else
            (context) => _RemoteBarBadge(host: _host!),
          (context) => IconButton(
            onPressed: widget.onNewChat,
            icon: const GlyphIcon(AppGlyphs.plus),
            tooltip: '新对话',
          ),
        ],
      ),
      body: LayoutBuilder(
        builder: (context, constraints) {
          // Everything under the hero lives in one bottom block. Capping it at
          // the body above the keyboard (and below the floating bar) lets the
          // composer's palette shrink and scroll instead of pushing the input
          // capsule off-screen when the keyboard is open.
          final bottomLimit = (constraints.maxHeight -
                  floatingBarBottomInset(context) -
                  8)
              .clamp(0.0, double.infinity)
              .toDouble();
          return Column(
            children: [
              Expanded(
                child: LayoutBuilder(
                  builder: (context, constraints) {
                    // Landscape phones leave roughly 200dp between the bar and
                    // the composer; shrink the hero so the continue card is not
                    // cut.
                    final compact = constraints.maxHeight < 300;
                    // In a short landscape window the hero can shrink to
                    // ~150dp; below that only the greeting fits, without the
                    // halo or the continue card.
                    final tight = constraints.maxHeight < 180;
                    final recent = _recentSession;
                    return ContentWidth(
                      maxWidth: kHomeContentWidth,
                      child: SingleChildScrollView(
                        padding: EdgeInsets.fromLTRB(
                          kPageInset,
                          context.contentTopPadding,
                          kPageInset,
                          8,
                        ),
                        child: ConstrainedBox(
                          constraints: BoxConstraints(
                            minHeight: (constraints.maxHeight -
                                    context.contentTopPadding -
                                    8)
                                .clamp(0.0, double.infinity)
                                .toDouble(),
                          ),
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              if (!tight)
                                Center(
                                  child: _Halo(
                                    color: context.colorScheme.primary,
                                    size: compact ? 60 : 84,
                                  ),
                                ),
                              SizedBox(
                                height: tight ? 0 : (compact ? 10 : 16),
                              ),
                              Text(
                                greetingForHour(DateTime.now().hour),
                                textAlign: TextAlign.center,
                                style: claudroidSerif(
                                  AppTextStyle.custom(
                                    context,
                                    size: tight ? 24 : (compact ? 26 : 30),
                                    leading: tight ? 30 : (compact ? 32 : 38),
                                  ),
                                ).copyWith(fontWeight: FontWeight.w500),
                              ),
                              SizedBox(height: tight ? 6 : 8),
                              Text(
                                _host == null
                                    ? '今天想让 Claude 在这台手机上做什么？'
                                    : '今天想让 Claude 在「${_host!.displayName}」上做什么？',
                                textAlign: TextAlign.center,
                                style: context.listSubtitleStyle,
                              ),
                              // Folds in on the first load instead of popping
                              // in above the composer; the lead-in gap folds
                              // with it.
                              RetainedFold(
                                open: recent != null,
                                isEmpty: recent == null,
                                slide: 6,
                                child: Padding(
                                  padding: EdgeInsets.only(
                                    top: compact ? 12 : 18,
                                  ),
                                  child: recent == null
                                      ? const SizedBox.shrink()
                                      : _RecentSessionCard(
                                          session: recent,
                                          onPressed: () =>
                                              widget.onOpenSession(recent.id),
                                        ),
                                ),
                              ),
                              if (widget.notice != null &&
                                  widget.notice!.isNotEmpty) ...[
                                const SizedBox(height: 18),
                                _StartupNotice(text: widget.notice!),
                              ],
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                ),
              ),
              ConstrainedBox(
                constraints: BoxConstraints(maxHeight: bottomLimit),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    AnimatedFold(
                      open: !_paletteOpen && !widget.engine.ready,
                      slide: 6,
                      child: _EngineHint(
                        engine: widget.engine,
                        onPressed: () =>
                            widget.onOpenSettings(SettingsDestination.engine),
                      ),
                    ),
                    // Prompt starters sit in the composer block, filling the
                    // band above it instead of leaving a hole between the
                    // continue card and the input. They stay out of the hero:
                    // a greeting plus a wall of chips reads as a menu.
                    AnimatedFold(
                      open: !_paletteOpen && _suggestions.isNotEmpty,
                      slide: 6,
                      child: ContentWidth(
                        maxWidth: kHomeContentWidth,
                        heightFactor: 1,
                        alignment: Alignment.center,
                        child: _SuggestionStrip(
                          items: _suggestions,
                          onSelect: (text) {
                            _input.text = text;
                            _inputFocus.requestFocus();
                          },
                        ),
                      ),
                    ),
                    AnimatedFold(
                      open: !_paletteOpen,
                      child: ContentWidth(
                        maxWidth: kHomeContentWidth,
                        heightFactor: 1,
                        alignment: Alignment.center,
                        child: _HostSelectionBar(
                          host: _host,
                          cwdLabel: _remoteCwdLabel,
                          onChooseHost: _chooseHost,
                          onChooseCwd: _chooseRemoteCwd,
                        ),
                      ),
                    ),
                    Flexible(
                      fit: FlexFit.loose,
                      child: ContentWidth(
                        maxWidth: kHomeContentWidth,
                        heightFactor: 1,
                        alignment: Alignment.center,
                        child: ChatComposer(
                          key: _composerKey,
                          bridge: widget.bridge,
                          controller: _input,
                          focusNode: _inputFocus,
                          running: false,
                          busy: _sending,
                          onSubmit: _submit,
                          onToast: widget.onToast,
                          hintText: '有什么可以帮你的？',
                          actions: _slashActions(),
                          onPaletteOpenChanged: (open) {
                            if (mounted && open != _paletteOpen) {
                              setState(() => _paletteOpen = open);
                            }
                          },
                          footnote: _host == null
                              ? permissionFootnote(
                                  widget.settings.str(
                                    'permissionMode',
                                    'BYPASS',
                                  ),
                                )
                              : remotePermissionFootnote(_host!.permissionMode),
                          bottomInset: context.bottomInset,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          );
        },
      ),
    );
  }

}

class _RecentSessionCard extends StatelessWidget {
  const _RecentSessionCard({required this.session, required this.onPressed});

  final ChatSession session;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final preview = session.preview.trim();
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 420),
        // The card fill is only one step above the paper; without a hairline
        // it disappears into the page in dark mode. The foreground decoration
        // draws over the card's own fill instead of being covered by it.
        child: Container(
          foregroundDecoration: BoxDecoration(
            borderRadius: BorderRadius.circular(AppCorner.md),
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.55),
            ),
          ),
          child: Card(
            onPressed: onPressed,
            padding: const EdgeInsets.fromLTRB(14, 10, 10, 10),
            child: Row(
              children: [
                GlyphIcon(AppGlyphs.sparkle, size: 18, color: scheme.primary),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        session.title.isEmpty ? '上次对话' : session.title,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: context.listTitleStyle,
                      ),
                      if (preview.isNotEmpty)
                        Text(
                          preview,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: AppTextStyle.caption1.of(context).copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                        ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                Text(
                  sessionTimeLabel(session.updatedAt),
                  style: AppTextStyle.caption2.of(context).copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
                const SizedBox(width: 2),
                GlyphIcon(
                  Glyphs.chevronForward,
                  size: 15,
                  color: scheme.onSurfaceVariant,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Halo extends StatelessWidget {
  const _Halo({required this.color, this.size = 84});

  final Color color;
  final double size;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: size,
      height: size,
      child: Stack(
        alignment: Alignment.center,
        // The glow reaches past the halo's bounds; clipping it would restore
        // the hard edge the halo exists to avoid.
        clipBehavior: Clip.none,
        children: [
          // A wide, very faint clay wash under the halo. The blob alone is a
          // flat sticker; the wash gives the hero a light source and lifts it
          // off the paper without raising the accent's coverage.
          Positioned(
            width: size * 2.1,
            height: size * 2.1,
            child: IgnorePointer(
              child: DecoratedBox(
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  gradient: RadialGradient(
                    colors: [
                      color.withValues(alpha: 0.07),
                      color.withValues(alpha: 0),
                    ],
                  ),
                ),
              ),
            ),
          ),
          OrganicHalo(
            size: size,
            color: color.withValues(alpha: 0.13),
          ),
          GlyphIcon(AppGlyphs.sparkle, size: size * 0.38, color: color),
        ],
      ),
    );
  }
}

class _SuggestionStrip extends StatelessWidget {
  const _SuggestionStrip({required this.items, required this.onSelect});

  final List<String> items;
  final ValueChanged<String> onSelect;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return SizedBox(
      height: 50,
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.fromLTRB(kPageInset, 2, kPageInset, 8),
        child: Row(
          children: [
            for (final text in items)
              Padding(
                padding: const EdgeInsets.only(right: 8),
                child: Semantics(
                  button: true,
                  child: GestureDetector(
                    behavior: HitTestBehavior.opaque,
                    onTap: () => onSelect(text),
                    child: Container(
                      height: 40,
                      padding: const EdgeInsets.symmetric(horizontal: 14),
                      decoration: BoxDecoration(
                        // One step darker than the page, so the chip reads as
                        // a control on the warm paper without a boxy border.
                        color: scheme.surfaceContainerHigh,
                        borderRadius: AppRadius.full,
                        border: Border.all(
                          color: scheme.outlineVariant.withValues(alpha: 0.5),
                        ),
                      ),
                      child: Center(
                        child: Text(
                          text,
                          maxLines: 1,
                          style: AppTextStyle.caption1
                              .of(context)
                              .copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _EngineHint extends StatelessWidget {
  const _EngineHint({required this.engine, required this.onPressed});

  final EngineState engine;
  final VoidCallback onPressed;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final message = switch (engine.phase) {
      'Working' =>
        '${engine.stage.isEmpty ? '正在准备引擎' : engine.stage}… ${(engine.fraction * 100).toInt()}%',
      'Failed' => '引擎初始化失败，点此查看原因',
      _ => 'Claude Code 尚未就绪',
    };
    final dot = engine.phase == 'Failed' ? scheme.error : scheme.primary;
    return Padding(
      padding: const EdgeInsets.fromLTRB(kPageInset, 0, kPageInset, 8),
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: onPressed,
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
          decoration: BoxDecoration(
            color: scheme.surfaceContainerHigh,
            borderRadius: AppRadius.full,
          ),
          child: Row(
            children: [
              Container(
                width: 6,
                height: 6,
                decoration: BoxDecoration(color: dot, shape: BoxShape.circle),
              ),
              const SizedBox(width: 9),
              Expanded(
                child: Text(
                  message,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: AppTextStyle.caption1.of(context).copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
              ),
              const SizedBox(width: 8),
              Text(
                '去设置',
                style: AppTextStyle.caption1.of(context).copyWith(
                      color: linkColor(scheme),
                      fontWeight: FontWeight.w600,
                    ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _StartupNotice extends StatelessWidget {
  const _StartupNotice({required this.text});

  final String text;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: scheme.error.withValues(alpha: 0.10),
        borderRadius: AppRadius.md,
      ),
      child: Text(
        '启动时没能连上原生桥接：$text\n'
        '先重新打开应用；仍然失败的话，在「设置 → 关于」里看引擎日志。',
        style: AppTextStyle.caption1.of(context).copyWith(
              color: scheme.error,
              height: 1.45,
            ),
      ),
    );
  }
}

String greetingForHour(int hour) => switch (hour) {
      >= 5 && <= 10 => '早上好',
      >= 11 && <= 13 => '中午好',
      >= 14 && <= 17 => '下午好',
      >= 18 && <= 22 => '晚上好',
      _ => '夜深了',
    };

/// The execution target under the greeting. The host pill opens the picker;
/// the directory pill is only present for a remote host and browses its roots.
class _HostSelectionBar extends StatelessWidget {
  const _HostSelectionBar({
    required this.host,
    required this.cwdLabel,
    required this.onChooseHost,
    required this.onChooseCwd,
  });

  final RemoteHost? host;
  final String cwdLabel;
  final VoidCallback onChooseHost;
  final VoidCallback onChooseCwd;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final remote = host;
    return Padding(
      padding: const EdgeInsets.fromLTRB(kPageInset, 0, kPageInset, 6),
      child: Wrap(
        alignment: WrapAlignment.center,
        crossAxisAlignment: WrapCrossAlignment.center,
        spacing: 8,
        runSpacing: 6,
        children: [
          _TargetPill(
            key: const ValueKey('home-host-pill'),
            glyph: remote == null ? AppGlyphs.cpu : AppGlyphs.plug,
            label: remote == null ? '本机' : remote.displayName,
            dotColor: remote == null
                ? scheme.success
                : switch (remote.phase) {
                    'online' => scheme.success,
                    'connecting' => scheme.primary,
                    'error' => scheme.error,
                    _ => scheme.onSurfaceVariant,
                  },
            onPressed: onChooseHost,
          ),
          if (remote != null)
            _TargetPill(
              key: const ValueKey('home-remote-cwd-pill'),
              glyph: AppGlyphs.folder,
              label: cwdLabel,
              onPressed: onChooseCwd,
            ),
        ],
      ),
    );
  }
}

class _TargetPill extends StatelessWidget {
  const _TargetPill({
    super.key,
    required this.glyph,
    required this.label,
    required this.onPressed,
    this.dotColor,
  });

  final Glyph glyph;
  final String label;
  final VoidCallback onPressed;
  final Color? dotColor;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return PressSurface(
      fill: scheme.surfaceContainerLow,
      shape: AppShape.full,
      onPressed: onPressed,
      padding: EdgeInsets.zero,
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 32),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 11, vertical: 4),
          decoration: BoxDecoration(
            borderRadius: AppRadius.full,
            border: Border.all(
              color: scheme.outlineVariant.withValues(alpha: 0.8),
            ),
          ),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              GlyphIcon(glyph, size: 15, color: scheme.onSurfaceVariant),
              const SizedBox(width: 6),
              ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 170),
                child: Text(
                  label,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: AppTextStyle.caption1
                      .of(context)
                      .copyWith(color: scheme.onSurfaceVariant),
                ),
              ),
              if (dotColor != null) ...[
                const SizedBox(width: 6),
                Container(
                  width: 6,
                  height: 6,
                  decoration: BoxDecoration(
                    color: dotColor,
                    shape: BoxShape.circle,
                  ),
                ),
              ],
              const SizedBox(width: 3),
              GlyphIcon(
                Glyphs.chevronDown,
                size: 13,
                color: scheme.onSurfaceVariant,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _RemoteBarBadge extends StatelessWidget {
  const _RemoteBarBadge({required this.host});

  final RemoteHost host;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    // The bar only has room for a short badge; long machine names used to
    // truncate to an unreadable "PC-20260824HJ…". The host's full name is in
    // the greeting and the pill above the composer, so the bar just states
    // that this page will execute remotely.
    final label = host.displayName.length <= 10 ? host.displayName : '远程执行';
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        GlyphIcon(AppGlyphs.plug, size: 14, color: scheme.primary),
        const SizedBox(width: 5),
        Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: AppTextStyle.caption1.of(context).copyWith(
                color: scheme.onSurfaceVariant,
              ),
        ),
      ],
    );
  }
}

final Listenable _neverBar = _NeverNotifier();
final ValueListenable<bool> _neverLoading = _NeverValueListenable();

class _NeverNotifier extends ChangeNotifier {}

class _NeverValueListenable implements ValueListenable<bool> {
  const _NeverValueListenable();

  @override
  bool get value => false;

  @override
  void addListener(VoidCallback listener) {}

  @override
  void removeListener(VoidCallback listener) {}
}
