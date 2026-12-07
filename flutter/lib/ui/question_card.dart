import 'dart:async';

import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:prism_ui/icons/icons.dart';
import 'package:prism_ui/prism_ui.dart';

import '../models/remote.dart';
import 'glyphs.dart';
import 'selection_menu.dart';

/// An inline card for an `AskUserQuestion` tool call forwarded by the remote
/// daemon.
///
/// Unlike a permission ask, the answer itself is the payload: the daemon puts
/// the selected labels (or free-form text) into `updatedInput.answers`, keyed by
/// the exact question text. The daemon still fails closed, so a timeout or a
/// dropped connection skips the question instead of leaving the CLI parked.
class QuestionCard extends StatefulWidget {
  const QuestionCard({
    super.key,
    required this.permission,
    required this.input,
    required this.onSubmit,
    required this.onSkip,
  });

  final PendingPermission permission;

  /// Null when the host sent an input this client cannot parse; the card then
  /// offers only "跳过" rather than letting an empty answer run the tool.
  final AskUserQuestionInput? input;

  /// Throwing leaves the card usable and shows the page's toast.
  final Future<void> Function(Map<String, String> answers) onSubmit;
  final Future<void> Function() onSkip;

  @override
  State<QuestionCard> createState() => _QuestionCardState();
}

class _QuestionCardState extends State<QuestionCard> {
  Timer? _ticker;
  bool _busy = false;
  int _remainingSeconds = 0;

  /// Selected option labels per question. A single-select question keeps at
  /// most one entry; a multi-select question toggles them independently.
  late List<Set<String>> _selected;
  late List<bool> _otherSelected;
  late List<TextEditingController> _custom;

  List<AskQuestion> get _questions =>
      widget.input?.questions ?? const <AskQuestion>[];

  @override
  void initState() {
    super.initState();
    _resetAnswers();
    _syncTimer();
  }

  @override
  void didUpdateWidget(covariant QuestionCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.permission.requestId != widget.permission.requestId ||
        oldWidget.permission.expiresAt != widget.permission.expiresAt ||
        (oldWidget.input?.questions.length ?? 0) !=
            (widget.input?.questions.length ?? 0)) {
      _busy = false;
      _disposeAnswers();
      _resetAnswers();
      _syncTimer();
    }
  }

  @override
  void dispose() {
    _ticker?.cancel();
    _disposeAnswers();
    super.dispose();
  }

  void _resetAnswers() {
    final count = _questions.length;
    _selected = List.generate(count, (_) => <String>{});
    _otherSelected = List.filled(count, false);
    _custom = List.generate(count, (_) => TextEditingController());
  }

  void _disposeAnswers() {
    for (final controller in _custom) {
      controller.dispose();
    }
  }

  void _syncTimer() {
    _ticker?.cancel();
    _ticker = null;
    _remainingSeconds = _computeRemaining();
    if (widget.permission.expiresAt <= 0) return;
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      final next = _computeRemaining();
      if (next != _remainingSeconds) {
        setState(() => _remainingSeconds = next);
      }
      if (next <= 0) {
        _ticker?.cancel();
        _ticker = null;
      }
    });
  }

  int _computeRemaining() {
    final millis = widget.permission.remainingMs();
    if (millis <= 0) return 0;
    return (millis / 1000).ceil();
  }

  bool get _expired =>
      widget.permission.expiresAt > 0 && _remainingSeconds <= 0 && !_busy;

  void _choose(int index, AskQuestionOption option) {
    final question = _questions[index];
    setState(() {
      if (question.multiSelect) {
        if (!_selected[index].remove(option.label)) {
          _selected[index].add(option.label);
        }
      } else {
        _selected[index] = {option.label};
        _otherSelected[index] = false;
      }
    });
  }

  void _toggleOther(int index) {
    setState(() {
      if (_otherSelected[index]) {
        _otherSelected[index] = false;
        _custom[index].clear();
      } else {
        _otherSelected[index] = true;
        if (!_questions[index].multiSelect) _selected[index].clear();
      }
    });
  }

  /// The answer string for one question, or an empty string when unanswered.
  /// Multi-select answers are comma-separated labels, matching the CLI schema.
  String _answerFor(int index) {
    final parts = <String>[
      ..._selected[index],
      if (_otherSelected[index]) _custom[index].text.trim(),
    ];
    return parts.where((part) => part.isNotEmpty).join(', ');
  }

  bool get _complete {
    if (_questions.isEmpty) return false;
    for (var i = 0; i < _questions.length; i++) {
      if (_answerFor(i).isEmpty) return false;
    }
    return true;
  }

  Future<void> _submit() async {
    if (_busy || _expired || !_complete) return;
    final answers = <String, String>{
      for (var i = 0; i < _questions.length; i++)
        _questions[i].question: _answerFor(i),
    };
    setState(() => _busy = true);
    try {
      await widget.onSubmit(answers);
    } catch (_) {
      // The page already toasted the failure; let the user try again.
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _skip() async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await widget.onSkip();
    } catch (_) {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final expired = _expired;
    return Container(
      decoration: BoxDecoration(
        color: scheme.surfaceBright,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: expired
              ? scheme.error.withValues(alpha: 0.4)
              : scheme.outlineVariant.withValues(alpha: 0.7),
        ),
      ),
      padding: const EdgeInsets.fromLTRB(14, 12, 14, 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Container(
                width: 34,
                height: 34,
                decoration: BoxDecoration(
                  color: scheme.primaryContainer,
                  shape: BoxShape.circle,
                ),
                child: Center(
                  child: GlyphIcon(
                    AppGlyphs.sparkle,
                    size: 17,
                    color: scheme.onPrimaryContainer,
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Claude 有问题要问你',
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: AppTextStyle.callout
                          .of(context, emphasized: true)
                          .copyWith(color: scheme.onSurface),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      _statusLine(expired),
                      style: AppTextStyle.caption2.of(context).copyWith(
                            color: expired
                                ? scheme.error
                                : scheme.onSurfaceVariant,
                          ),
                    ),
                  ],
                ),
              ),
              Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: AppRadius.full,
                ),
                child: Text(
                  '提问',
                  style: AppTextStyle.caption2.of(context).copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          if (_questions.isEmpty)
            Text(
              '这次提问的内容无法解析，请跳过。',
              style: AppTextStyle.caption1.of(context).copyWith(
                    color: scheme.onSurfaceVariant,
                    height: 1.4,
                  ),
            )
          else
            ConstrainedBox(
              // Four questions with descriptions can be taller than the space
              // above the composer; scroll inside the card instead of pushing
              // the input box off screen.
              constraints: const BoxConstraints(maxHeight: 320),
              child: SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (var i = 0; i < _questions.length; i++)
                      _questionBlock(context, i, last: i == _questions.length - 1),
                  ],
                ),
              ),
            ),
          const SizedBox(height: 8),
          Wrap(
            alignment: WrapAlignment.end,
            crossAxisAlignment: WrapCrossAlignment.center,
            spacing: 6,
            runSpacing: 6,
            children: [
              if (_busy)
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 12),
                  child: ActivityIndicator(
                    size: 15,
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              _action(
                context,
                label: '跳过',
                foreground: scheme.error,
                onPressed: _busy ? null : _skip,
              ),
              _action(
                context,
                label: '提交回答',
                fill: scheme.primaryContainer,
                foreground: scheme.onPrimaryContainer,
                onPressed:
                    _busy || expired || !_complete ? null : _submit,
              ),
            ],
          ),
          if (!_complete && _questions.isNotEmpty && !_busy)
            Padding(
              padding: const EdgeInsets.only(top: 6),
              child: Text(
                '请回答全部问题后提交，或选择跳过',
                textAlign: TextAlign.end,
                style: AppTextStyle.caption2.of(context).copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _questionBlock(BuildContext context, int index, {required bool last}) {
    final scheme = context.colorScheme;
    final question = _questions[index];
    return Padding(
      padding: EdgeInsets.only(bottom: last ? 0 : 14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (question.header.isNotEmpty) ...[
            Align(
              alignment: Alignment.centerLeft,
              child: Container(
                padding:
                    const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainerHigh,
                  borderRadius: AppRadius.full,
                ),
                child: Text(
                  question.header,
                  style: AppTextStyle.caption2.of(context).copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                ),
              ),
            ),
            const SizedBox(height: 5),
          ],
          Text(
            question.question,
            style: AppTextStyle.callout
                .of(context, emphasized: true)
                .copyWith(color: scheme.onSurface, height: 1.35),
          ),
          const SizedBox(height: 6),
          for (final option in question.options)
            Padding(
              padding: const EdgeInsets.only(bottom: 5),
              child: _optionRow(
                context,
                selected: _selected[index].contains(option.label),
                label: option.label,
                description: option.description,
                onTap: () => _choose(index, option),
              ),
            ),
          _optionRow(
            context,
            selected: _otherSelected[index],
            label: '其他',
            description: '自行输入回答',
            onTap: () => _toggleOther(index),
          ),
          if (_otherSelected[index]) ...[
            const SizedBox(height: 5),
            Container(
              padding:
                  const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              decoration: BoxDecoration(
                color: scheme.surfaceContainerHigh,
                borderRadius: AppRadius.md,
              ),
              child: TextField(
                controller: _custom[index],
                contextMenuBuilder: appEditableTextMenu,
                minLines: 1,
                maxLines: 3,
                keyboardType: TextInputType.text,
                textInputAction: TextInputAction.done,
                onChanged: (_) => setState(() {}),
                style: AppTextStyle.caption1
                    .of(context)
                    .copyWith(color: scheme.onSurface),
                decoration: const InputDecoration(
                  hintText: '输入自定义回答…',
                  border: NoInputBorder(),
                  isDense: true,
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }

  Widget _optionRow(
    BuildContext context, {
    required bool selected,
    required String label,
    required String description,
    required VoidCallback onTap,
  }) {
    final scheme = context.colorScheme;
    return PressSurface(
      fill: selected ? scheme.primaryContainer : scheme.surfaceContainerHigh,
      shape: AppShape.md,
      foreground: scheme.onSurface,
      onPressed: onTap,
      padding: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 8),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Padding(
              padding: const EdgeInsets.only(top: 2),
              child: Container(
                width: 15,
                height: 15,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  color: selected ? scheme.primary : null,
                  border: Border.all(
                    color: selected ? scheme.primary : scheme.outline,
                    width: 1.4,
                  ),
                ),
                child: selected
                    ? Center(
                        child: Container(
                          width: 5,
                          height: 5,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: scheme.onPrimary,
                          ),
                        ),
                      )
                    : null,
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    label,
                    style: AppTextStyle.caption1
                        .of(context, emphasized: true)
                        .copyWith(
                          color: selected
                              ? scheme.onPrimaryContainer
                              : scheme.onSurface,
                        ),
                  ),
                  if (description.isNotEmpty) ...[
                    const SizedBox(height: 1),
                    Text(
                      description,
                      style: AppTextStyle.caption2.of(context).copyWith(
                            color: selected
                                ? scheme.onPrimaryContainer
                                    .withValues(alpha: 0.75)
                                : scheme.onSurfaceVariant,
                            height: 1.35,
                          ),
                    ),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _action(
    BuildContext context, {
    required String label,
    required VoidCallback? onPressed,
    Color? fill,
    Color? foreground,
  }) {
    final scheme = context.colorScheme;
    final ink = foreground ?? scheme.onSurfaceVariant;
    return PressSurface(
      fill: fill ?? scheme.surfaceContainerHigh,
      shape: AppShape.full,
      foreground: ink,
      onPressed: onPressed,
      padding: EdgeInsets.zero,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
        child: Text(
          label,
          style: AppTextStyle.caption1
              .of(context, emphasized: true)
              .copyWith(color: onPressed == null ? ink.withValues(alpha: 0.4) : ink),
        ),
      ),
    );
  }

  String _statusLine(bool expired) {
    if (expired) return '已超过回答时限，主机将跳过这次提问';
    if (_busy) return '正在发送回答…';
    if (widget.permission.expiresAt <= 0) return '等待你的回答';
    final seconds = _remainingSeconds;
    final minutes = seconds ~/ 60;
    final rest = (seconds % 60).toString().padLeft(2, '0');
    return '$minutes:$rest 后自动跳过 · 主机默认安全拒绝';
  }
}
