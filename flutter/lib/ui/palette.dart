import 'package:flutter/widgets.dart';
import 'package:prism_ui/color.dart';
import 'package:prism_ui/color_scheme.dart';

/// Seed for the whole palette: Claude's clay orange, the accent claude.ai
/// uses in both its light and dark themes, so the derived surfaces stay on the
/// warm paper side instead of drifting blue.
///
/// Lives outside `app.dart` so the settings preview can rebuild the light and
/// dark schemes without importing the shell (which imports the settings page).
const kSeedColor = Color(0xFFD97757);

// Warm paper neutrals. They replace the seed-derived surfaces, which read as
// rosy peach once prism_ui lifts their chroma; the seed still drives primary,
// containers and the liquid-glass tints.
const _paperLight = Color(0xFFF8F4ED);
// Cards sit on the page and need a visible step: the old `#FBF9F4` was only a
// few RGB points from the paper and read as the same flat surface, especially
// with the glass chrome above it.
const _paperBrightLight = Color(0xFFFFFCF6);
const _paperLowestLight = Color(0xFFFFFDF9);
const _paperHighLight = Color(0xFFF0EAE0);
const _paperHighestLight = Color(0xFFE8E0D2);
const _inkLight = Color(0xFF2D2520);
const _graphiteLight = Color(0xFF5A4F44);
const _outlineLight = Color(0xFFB5AB9E);
const _sandLight = Color(0xFFDDD2BD);
const _accentInkLight = Color(0xFFA64C2F);

const _paperDark = Color(0xFF1B1815);
const _paperBrightDark = Color(0xFF24201C);
const _paperLowestDark = Color(0xFF151310);
const _paperHighDark = Color(0xFF2A251F);
const _paperHighestDark = Color(0xFF332D26);
const _inkDark = Color(0xFFF2EAE0);
const _graphiteDark = Color(0xFFC9BFB3);
const _outlineDark = Color(0xFF8A7D6E);
const _sandDark = Color(0xFF443C34);

/// The app's colour scheme: FlClash's generated structure and liquid-glass
/// tints, with Claude's warm neutral paper swapped in for every surface role.
///
/// Dark mode keeps the brand clay as `primary` instead of a lightened tint:
/// the old salmon-leaning `#E08B6C` read as washed out on the warm dark paper.
///
/// Both schemes are built once: `seededColorScheme` runs a full seed palette
/// derivation, and progress events rebuild the settings pages (and the theme
/// preview) many times per second.
ColorScheme claudroidColorScheme(Brightness brightness) =>
    brightness == Brightness.dark ? _darkScheme : _lightScheme;

final ColorScheme _lightScheme = _buildScheme(Brightness.light);
final ColorScheme _darkScheme = _buildScheme(Brightness.dark);

ColorScheme _buildScheme(Brightness brightness) {
  final base = seededColorScheme(seedColor: kSeedColor, brightness: brightness);
  if (brightness == Brightness.dark) {
    return base.copyWith(
      surface: _paperDark,
      surfaceDim: _paperDark,
      surfaceBright: _paperBrightDark,
      surfaceContainerLowest: _paperLowestDark,
      surfaceContainerLow: _paperDark,
      surfaceContainer: _paperDark,
      surfaceContainerHigh: _paperHighDark,
      surfaceContainerHighest: _paperHighestDark,
      onSurface: _inkDark,
      onSurfaceVariant: _graphiteDark,
      outline: _outlineDark,
      outlineVariant: _sandDark,
      primary: kSeedColor,
      onPrimary: const Color(0xFF33170E),
      primaryContainer: const Color(0xFF5A2E1E),
      onPrimaryContainer: const Color(0xFFF6D8C9),
      inverseSurface: _inkDark,
      onInverseSurface: _paperDark,
      inversePrimary: const Color(0xFFA64C2F),
    );
  }
  return base.copyWith(
    surface: _paperLight,
    surfaceDim: _paperHighLight,
    surfaceBright: _paperBrightLight,
    surfaceContainerLowest: _paperLowestLight,
    surfaceContainerLow: _paperBrightLight,
    surfaceContainer: _paperLight,
    surfaceContainerHigh: _paperHighLight,
    surfaceContainerHighest: _paperHighestLight,
    onSurface: _inkLight,
    onSurfaceVariant: _graphiteLight,
    outline: _outlineLight,
    outlineVariant: _sandLight,
    primary: kSeedColor,
    onPrimary: const Color(0xFFFFFFFF),
    primaryContainer: const Color(0xFFF2DDD0),
    onPrimaryContainer: _accentInkLight,
    inverseSurface: _inkLight,
    onInverseSurface: _paperBrightLight,
    inversePrimary: kSeedColor,
  );
}

/// Text-safe terracotta for links and small accent labels. In light mode
/// `primary` is too light for body-size text on paper, so links use the darker
/// clay ink; dark mode can use the brand clay itself.
Color linkColor(ColorScheme scheme) =>
    scheme.brightness == Brightness.dark ? scheme.primary : _accentInkLight;

/// Accent pairs for the settings hub's icon badges.
///
/// The reference layout gives every section its own colour, but Claude's
/// palette is all paper and clay: honey and sage stay desaturated enough to
/// sit on the warm surfaces without turning the hub into a colour wall, while
/// clay keeps the brand orange so the accent reads the same as the rest of
/// the app.
enum SettingsTone { clay, honey, sage }

class ToneColors {
  const ToneColors({required this.ink, required this.fill});

  /// Glyph colour; tuned for contrast against [fill].
  final Color ink;

  /// Circular badge behind the glyph.
  final Color fill;
}

ToneColors settingsTone(ColorScheme scheme, SettingsTone tone) {
  final dark = scheme.brightness == Brightness.dark;
  return switch (tone) {
    SettingsTone.clay => dark
        ? const ToneColors(ink: kSeedColor, fill: Color(0xFF3A241B))
        : const ToneColors(ink: Color(0xFFB4543A), fill: Color(0xFFF4E1D5)),
    SettingsTone.honey => dark
        ? const ToneColors(ink: Color(0xFFE0B96A), fill: Color(0xFF342B18))
        : const ToneColors(ink: Color(0xFF94660F), fill: Color(0xFFF3E8CC)),
    SettingsTone.sage => dark
        ? const ToneColors(ink: Color(0xFFA9C0AA), fill: Color(0xFF232C22))
        : const ToneColors(ink: Color(0xFF55705A), fill: Color(0xFFE4EBE1)),
  };
}
