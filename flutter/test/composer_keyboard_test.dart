import 'package:claudroid_ui/ui/app.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prism_ui/prism_ui.dart';

void main() {
  testWidgets('the slash palette leaves the input above the keyboard', (
    tester,
  ) async {
    // A phone-sized view with a keyboard as tall as Gboard's on a 1080p
    // screen. The palette used to be a fixed block in the page column, so the
    // composer overflowed the keyboard-resized body and the capsule sat under
    // the keyboard.
    tester.view.physicalSize = const Size(1080, 2344);
    tester.view.devicePixelRatio = 2.75;
    tester.view.viewInsets = const FakeViewPadding(bottom: 900);
    addTearDown(tester.view.reset);

    await tester.pumpWidget(const ClaudroidApp());
    await tester.pump();

    await tester.enterText(find.byType(TextField), '/');
    // One frame commits the palette, the next lets its fold (and the folded
    // suggestions above it) settle.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));

    final keyboardTop = (2344 - 900) / 2.75;
    final input = tester.getRect(find.byType(TextField));
    expect(input.top, greaterThanOrEqualTo(0));
    expect(input.bottom, lessThanOrEqualTo(keyboardTop + 0.5));

    // The list is above the input, below the floating bar, and scrolls the
    // commands that no longer fit instead of overflowing.
    final firstCommand = tester.getRect(find.text('切换模型'));
    expect(firstCommand.top, greaterThanOrEqualTo(72));
    expect(firstCommand.bottom, lessThan(input.top));
    final paletteScroll = find.ancestor(
      of: find.text('切换模型'),
      matching: find.byType(Scrollable),
    );
    expect(paletteScroll, findsOneWidget);
    final position = tester.state<ScrollableState>(paletteScroll).position;
    expect(position.maxScrollExtent, greaterThan(0));
  });
}
