import 'package:claudroid_ui/ui/blur_settings.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('stored values map onto the three levels', () {
    expect(BlurLevel.fromSetting(0), BlurLevel.light);
    expect(BlurLevel.fromSetting(1), BlurLevel.medium);
    expect(BlurLevel.fromSetting(2), BlurLevel.strong);
    // Unknown values fall back to the default rather than inventing a tier.
    expect(BlurLevel.fromSetting(9), BlurLevel.medium);
    expect(BlurLevel.fromSetting(-1), BlurLevel.medium);
  });

  test('the levels get stronger in order and the default is above the old bar', () {
    expect(BlurLevel.light.scale, lessThan(BlurLevel.medium.scale));
    expect(BlurLevel.medium.scale, lessThan(BlurLevel.strong.scale));
    expect(BlurLevel.medium.scale, greaterThan(1));
  });

  testWidgets('the scope supplies the level and defaults to medium', (
    tester,
  ) async {
    late BlurLevel inside;
    late BlurLevel outside;
    await tester.pumpWidget(
      Column(
        children: [
          Builder(
            builder: (context) {
              outside = BlurSettings.of(context);
              return const SizedBox();
            },
          ),
          BlurSettings(
            level: BlurLevel.strong,
            child: Builder(
              builder: (context) {
                inside = BlurSettings.of(context);
                return const SizedBox();
              },
            ),
          ),
        ],
      ),
    );

    expect(outside, BlurLevel.medium);
    expect(inside, BlurLevel.strong);
  });
}
