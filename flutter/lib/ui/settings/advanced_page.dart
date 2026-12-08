import 'package:flutter/widgets.dart';

import '../glyphs.dart';
import 'settings_controller.dart';
import 'settings_dialogs.dart';
import 'settings_widgets.dart';

class AdvancedPage extends StatelessWidget {
  const AdvancedPage({super.key, required this.controller});

  final SettingsController controller;

  String _envSummary() {
    final raw = controller.settings.str('extraEnv');
    final lines = raw
        .split('\n')
        .map((line) => line.trim())
        .where((line) => line.isNotEmpty)
        .length;
    return lines == 0 ? '未设置' : '已设置 $lines 条';
  }

  @override
  Widget build(BuildContext context) {
    return SettingsScaffold(
      title: '高级',
      listenable: controller,
      builder: (context) => [_runSection(context), _promptSection(context)],
    );
  }

  Widget _runSection(BuildContext context) {
    final settings = controller.settings;
    return SettingsSection(
      title: '更新与运行',
      first: true,
      items: [
        SettingsSwitchRow(
          label: '启动时自动检查更新',
          value: settings.flag('autoUpdate', true),
          onChanged: (value) => controller.patch({'autoUpdate': value}),
        ),
        SettingsValueRow(
          label: '最大轮数',
          value: settings.intOr('maxTurns') == 0
              ? '默认'
              : '${settings.intOr('maxTurns')}',
          onPressed: () => editSettingNumber(
            context,
            controller,
            title: '最大轮数',
            key: 'maxTurns',
            current: settings.intOr('maxTurns'),
            hint: '0 = 默认',
          ),
        ),
        SettingsValueRow(
          label: '历史会话压缩',
          value: settings.intOr('sessionCompressDays') == 0
              ? '关闭'
              : '${settings.intOr('sessionCompressDays')} 天后',
          onPressed: () => editSettingNumber(
            context,
            controller,
            title: '历史会话压缩',
            key: 'sessionCompressDays',
            current: settings.intOr('sessionCompressDays'),
            hint: '闲置多少天后压缩本机会话（会移除思考过程），0 = 关闭',
          ),
        ),
        _CompactSessionsRow(controller: controller),
      ],
    );
  }

  Widget _promptSection(BuildContext context) {
    final settings = controller.settings;
    return SettingsSection(
      title: '提示词',
      description: '额外环境变量每行一条 KEY=VALUE，只对之后的 CLI 进程生效。',
      items: [
        SettingsValueRow(
          label: '系统提示词',
          value: settings.str('extraSystemPrompt').isEmpty ? '未设置' : '已设置',
          onPressed: () => editSettingText(
            context,
            controller,
            title: '系统提示词',
            key: 'extraSystemPrompt',
            current: settings.str('extraSystemPrompt'),
            hint: '附加给 CLI 的系统提示词',
            emptyLabel: '清空',
          ),
        ),
        SettingsValueRow(
          label: '额外环境变量',
          value: _envSummary(),
          onPressed: () => editSettingText(
            context,
            controller,
            title: '额外环境变量',
            key: 'extraEnv',
            current: settings.str('extraEnv'),
            hint: '每行一条 KEY=VALUE',
            emptyLabel: '清空',
          ),
        ),
      ],
    );
  }
}

/// Manual trigger for the ageing sweep; the same policy runs on app start.
class _CompactSessionsRow extends StatefulWidget {
  const _CompactSessionsRow({required this.controller});

  final SettingsController controller;

  @override
  State<_CompactSessionsRow> createState() => _CompactSessionsRowState();
}

class _CompactSessionsRowState extends State<_CompactSessionsRow> {
  bool _busy = false;

  Future<void> _run() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      final count = await widget.controller.bridge.compactSessions();
      widget.controller.onToast(
        count == 0 ? '没有需要压缩的历史会话。' : '已压缩 $count 个历史会话。',
      );
    } catch (error) {
      widget.controller.onToast('$error', isError: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return SettingsActionRow(
      label: _busy ? '正在压缩…' : '立即压缩历史会话',
      glyph: AppGlyphs.backup,
      busy: _busy,
      onPressed: _busy ? null : _run,
    );
  }
}
