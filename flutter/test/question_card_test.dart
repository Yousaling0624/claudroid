import 'dart:convert';

import 'package:claudroid_ui/models/remote.dart';
import 'package:claudroid_ui/ui/question_card.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prism_ui/prism_ui.dart';

PendingPermission _permission(String inputJson, {int expiresAt = 0}) =>
    PendingPermission(
      requestId: 'req-q',
      toolName: 'AskUserQuestion',
      inputJson: inputJson,
      expiresAt: expiresAt,
    );

AskUserQuestionInput _input(List<Map<String, Object?>> questions) =>
    AskUserQuestionInput.tryParse(jsonEncode({'questions': questions}))!;

Widget _harness(Widget child) => PrismApp(
      home: ViewScope(
        size: const Size(400, 800),
        isMobile: true,
        child: Center(child: child),
      ),
    );

void main() {
  testWidgets('single-select answer is keyed by the question text', (
    tester,
  ) async {
    Map<String, String>? got;
    final input = _input([
      {
        'question': 'Which library?',
        'header': 'Library',
        'multiSelect': false,
        'options': [
          {'label': 'A', 'description': 'first'},
          {'label': 'B', 'description': 'second'},
        ],
      },
    ]);
    await tester.pumpWidget(
      _harness(
        QuestionCard(
          permission: _permission('{}'),
          input: input,
          onSubmit: (answers) async => got = answers,
          onSkip: () async {},
        ),
      ),
    );
    await tester.tap(find.text('A'));
    await tester.pump();
    await tester.tap(find.text('提交回答'));
    await tester.pump();
    expect(got, {'Which library?': 'A'});
  });

  testWidgets('multi-select joins labels with commas', (tester) async {
    Map<String, String>? got;
    final input = _input([
      {
        'question': 'Which features?',
        'header': 'Features',
        'multiSelect': true,
        'options': [
          {'label': 'A', 'description': ''},
          {'label': 'B', 'description': ''},
          {'label': 'C', 'description': ''},
        ],
      },
    ]);
    await tester.pumpWidget(
      _harness(
        QuestionCard(
          permission: _permission('{}'),
          input: input,
          onSubmit: (answers) async => got = answers,
          onSkip: () async {},
        ),
      ),
    );
    await tester.tap(find.text('A'));
    await tester.tap(find.text('C'));
    await tester.pump();
    await tester.tap(find.text('提交回答'));
    await tester.pump();
    expect(got, {'Which features?': 'A, C'});
  });

  testWidgets('other accepts free-form text', (tester) async {
    Map<String, String>? got;
    final input = _input([
      {
        'question': 'Which library?',
        'header': 'Library',
        'multiSelect': false,
        'options': [
          {'label': 'A', 'description': ''},
          {'label': 'B', 'description': ''},
        ],
      },
    ]);
    await tester.pumpWidget(
      _harness(
        QuestionCard(
          permission: _permission('{}'),
          input: input,
          onSubmit: (answers) async => got = answers,
          onSkip: () async {},
        ),
      ),
    );
    await tester.tap(find.text('其他'));
    await tester.pump();
    await tester.enterText(find.byType(TextField), '我自己选');
    await tester.pump();
    await tester.tap(find.text('提交回答'));
    await tester.pump();
    expect(got, {'Which library?': '我自己选'});
  });

  testWidgets('skip denies without answers', (tester) async {
    var skipped = false;
    final input = _input([
      {
        'question': 'Which library?',
        'header': 'Library',
        'multiSelect': false,
        'options': [
          {'label': 'A', 'description': ''},
          {'label': 'B', 'description': ''},
        ],
      },
    ]);
    await tester.pumpWidget(
      _harness(
        QuestionCard(
          permission: _permission('{}'),
          input: input,
          onSubmit: (answers) async {},
          onSkip: () async => skipped = true,
        ),
      ),
    );
    await tester.tap(find.text('跳过'));
    await tester.pump();
    expect(skipped, isTrue);
  });

  testWidgets('unparsable input only offers skip', (tester) async {
    await tester.pumpWidget(
      _harness(
        QuestionCard(
          permission: _permission('{oops'),
          input: null,
          onSubmit: (answers) async {},
          onSkip: () async {},
        ),
      ),
    );
    expect(find.text('提交回答'), findsOneWidget);
    expect(find.text('跳过'), findsOneWidget);
    expect(find.textContaining('无法解析'), findsOneWidget);
    final submit = tester.widget<PressSurface>(
      find.ancestor(
        of: find.text('提交回答'),
        matching: find.byType(PressSurface),
      ),
    );
    expect(submit.onPressed, isNull);
  });
}
