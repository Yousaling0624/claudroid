import 'package:flutter/widgets.dart';

/// The app-wide strength of the frosted scroll edge. One value drives every
/// page bar, so a phone that scrolls busy content under the title can pick
/// more blur without any page drifting from another.
///
/// [scale] multiplies the bar's base sigmas; the levels are deliberately
/// coarse. The setting is stored as [setting] in `AppSettings.blurLevel`.
enum BlurLevel {
  light(0, '轻', 1.0),
  medium(1, '中', 1.5),
  strong(2, '强', 2.0);

  const BlurLevel(this.setting, this.label, this.scale);

  final int setting;
  final String label;
  final double scale;

  static BlurLevel fromSetting(int value) => switch (value) {
    0 => BlurLevel.light,
    2 => BlurLevel.strong,
    _ => BlurLevel.medium,
  };
}

/// Carries the chosen [BlurLevel] above the navigator so every page bar reads
/// the same value. The shell rebuilds only when the level changes.
class BlurSettings extends InheritedWidget {
  const BlurSettings({super.key, required this.level, required super.child});

  final BlurLevel level;

  static BlurLevel of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<BlurSettings>()?.level ??
      BlurLevel.medium;

  @override
  bool updateShouldNotify(BlurSettings oldWidget) => level != oldWidget.level;
}
