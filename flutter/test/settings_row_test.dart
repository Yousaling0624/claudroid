import 'package:claudroid_ui/ui/glyphs.dart';
import 'package:claudroid_ui/ui/settings/settings_widgets.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prism_ui/icons/icons.dart';
import 'package:prism_ui/prism_ui.dart';

Widget _harness(Widget child) => PrismApp(
  home: ViewScope(
    size: const Size(400, 800),
    isMobile: true,
    child: Builder(
      builder: (context) => IconTheme(
        data: IconThemeData(color: context.colorScheme.onSurface, size: 24),
        child: Surface(
          color: context.colorScheme.surface,
          child: child,
        ),
      ),
    ),
  ),
);

void main() {
  testWidgets('settings rows distinguish navigation, menus and text edits', (
    tester,
  ) async {
    await tester.pumpWidget(
      _harness(
        Column(
          children: [
            SettingsEntryRow(
              glyph: AppGlyphs.folder,
              title: '工作区',
              onTap: () {},
            ),
            const SettingsPickerRow<String>(
              label: '协议',
              value: 'Anthropic',
              options: [],
            ),
            SettingsValueRow(
              label: 'Base URL',
              value: '',
              onPressed: () {},
            ),
            SettingsValueRow(
              label: '存储占用',
              value: '点击读取',
              trailingGlyph: AppGlyphs.refresh,
              onPressed: () {},
            ),
          ],
        ),
      ),
    );

    expect(
      find.byWidgetPredicate(
        (w) => w is GlyphIcon && w.glyph == Glyphs.chevronForward,
      ),
      findsOneWidget,
    );
    expect(
      find.byWidgetPredicate(
        (w) => w is GlyphIcon && w.glyph == Glyphs.picker,
      ),
      findsOneWidget,
    );
    expect(
      find.byWidgetPredicate(
        (w) => w is GlyphIcon && w.glyph == AppGlyphs.edit,
      ),
      findsOneWidget,
    );
    expect(
      find.byWidgetPredicate(
        (w) => w is GlyphIcon && w.glyph == AppGlyphs.refresh,
      ),
      findsOneWidget,
    );
  });

  testWidgets('wide row actions keep their own line under the subtitle', (
    tester,
  ) async {
    await tester.pumpWidget(
      _harness(
        Column(
          children: [
            SettingsRow(
              title: const Text('模型列表'),
              subtitle: const Text('从接口拉取后可搜索选择'),
              actions: Wrap(
                spacing: 8,
                runSpacing: 8,
                alignment: WrapAlignment.end,
                children: const [
                  SizedBox(
                    width: 140,
                    height: 32,
                    child: Text('拉取模型列表'),
                  ),
                  SizedBox(width: 100, height: 32, child: Text('测试连接')),
                ],
              ),
            ),
          ],
        ),
      ),
    );

    final subtitle = find.text('从接口拉取后可搜索选择');
    final action = find.text('拉取模型列表');
    expect(tester.getSize(subtitle).width, greaterThan(300));
    expect(tester.getSize(subtitle).height, lessThan(40));
    expect(
      tester.getTopLeft(action).dy,
      greaterThan(tester.getBottomLeft(subtitle).dy),
    );
  });
}
