import 'package:flutter/widgets.dart';
import 'package:prism_ui/icons/icons.dart';
import 'package:prism_ui/prism_ui.dart';

import '../models/remote.dart';
import 'dialog_list.dart';
import 'dialog_motion.dart';
import 'glyphs.dart';

/// Picks one of the host's Claude Code transcripts to import as a session.
///
/// Importing is also "continue": the bridge copies the transcript and the app
/// keeps the CLI session id, so the next turn resumes the same conversation.
Future<ClaudeSessionSummary?> showClaudeSessionsDialog(
  BuildContext context, {
  required List<ClaudeSessionSummary> sessions,
}) {
  return showClaudroidDialog<ClaudeSessionSummary>(
    context: context,
    child: _ClaudeSessionsDialog(sessions: sessions),
  );
}

class _ClaudeSessionsDialog extends StatelessWidget {
  const _ClaudeSessionsDialog({required this.sessions});

  final List<ClaudeSessionSummary> sessions;

  String _when(int millis) {
    if (millis <= 0) return '';
    final delta = DateTime.now().difference(
      DateTime.fromMillisecondsSinceEpoch(millis),
    );
    if (delta.inMinutes < 1) return '刚刚';
    if (delta.inHours < 1) return '${delta.inMinutes} 分钟前';
    if (delta.inDays < 1) return '${delta.inHours} 小时前';
    if (delta.inDays < 30) return '${delta.inDays} 天前';
    return '${delta.inDays ~/ 30} 个月前';
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: '主机上的 Claude 会话',
      child: ConstrainedBox(
        constraints: BoxConstraints(
          maxWidth: 380,
          maxHeight: MediaQuery.sizeOf(context).height * 0.62,
        ),
        child: sessions.isEmpty
            ? Text(
                '主机上没有找到 Claude 会话。',
                style: AppTextStyle.body.of(context),
              )
            : SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (final (index, session) in sessions.indexed)
                      DialogRowReveal(
                        index: index,
                        child: DialogListRow(
                          leading: const GlyphIcon(AppGlyphs.sparkle),
                          title: session.title.isEmpty
                              ? 'Claude 会话'
                              : session.title,
                          subtitle: [
                            if (session.cwd.isNotEmpty) session.cwd,
                            if (_when(session.updatedAt).isNotEmpty)
                              _when(session.updatedAt),
                          ].join(' · '),
                          onPressed: () =>
                              Navigator.of(context).pop(session),
                        ),
                      ),
                  ],
                ),
              ),
      ),
    );
  }
}
