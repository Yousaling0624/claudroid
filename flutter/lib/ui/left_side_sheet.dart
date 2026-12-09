import 'dart:math' as math;

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

/// A session drawer that really opens from the left edge.
///
/// prism_ui's `ModalSideSheetRoute` anchors its panel to the right edge even
/// on LTR layouts, so this app-level route keeps the same `SideSheet` surface,
/// elevation and durations but flips both the anchor and the slide direction.
/// Drag-to-close is intentionally omitted: Android back, the close button and
/// the barrier all dismiss it.
Future<T?> showLeftSideSheet<T>({
  required BuildContext context,
  required WidgetBuilder builder,
  Color? barrierColor,
}) {
  final localizations = UiLocalizations.of(context);
  return sheetNavigatorOf(context).push<T>(
    _LeftSideSheetRoute<T>(
      builder: builder,
      barrierColor: barrierColor ?? context.colorScheme.modalScrim,
      barrierLabel: localizations.close,
    ),
  );
}

class _LeftSideSheetRoute<T> extends PopupRoute<T>
    with SheetCoverRouteMixin<T> {
  _LeftSideSheetRoute({
    required this.builder,
    required this.barrierColor,
    this.barrierLabel,
  });

  final WidgetBuilder builder;

  @override
  final Color barrierColor;

  @override
  final String? barrierLabel;

  @override
  bool get barrierDismissible => true;

  @override
  Duration get transitionDuration => const Duration(milliseconds: 300);

  @override
  Duration get reverseTransitionDuration => const Duration(milliseconds: 200);

  @override
  Widget buildPage(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
  ) {
    final width = (MediaQuery.sizeOf(context).width * 0.88).clamp(
      300.0,
      560.0,
    );
    return DisplayFeatureSubScreen(
      child: ElevatedSurfaceTheme(
        child: Semantics(
          scopesRoute: true,
          namesRoute: true,
          explicitChildNodes: true,
          child: Align(
            alignment: Alignment.centerLeft,
            child: SizedBox(
              width: math.min(width, MediaQuery.sizeOf(context).width),
              height: double.infinity,
              child: _FrostedSideSheet(builder: builder),
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget buildTransitions(
    BuildContext context,
    Animation<double> animation,
    Animation<double> secondaryAnimation,
    Widget child,
  ) {
    final curved = CurvedAnimation(
      parent: animation,
      curve: Easing.standardDecelerate,
      reverseCurve: Easing.standardDecelerate.flipped,
    );
    return SlideTransition(
      position: Tween<Offset>(
        begin: const Offset(-1, 0),
        end: Offset.zero,
      ).animate(curved),
      child: child,
    );
  }
}

/// The drawer's material.
///
/// prism_ui's [SideSheet] is a plain [Surface], so the default panel is opaque
/// paper: the chat behind it only dims under the modal scrim. Wrapping the
/// sheet in [LiquidGlass] makes it a real frosted pane instead — the page and
/// the scrim show through, blurred, and the pane's own shadow lifts the
/// trailing edge off the content. The tint stays high enough (and the blur
/// strong enough) that the session list keeps its contrast. High contrast
/// keeps the opaque fallback, matching [ClaudroidBar].
class _FrostedSideSheet extends StatelessWidget {
  const _FrostedSideSheet({required this.builder});

  final WidgetBuilder builder;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final page = SurfaceLevel.page.colorOf(scheme);
    final dark = scheme.brightness == Brightness.dark;
    final glass =
        LiquidGlassScope.of(context) &&
        !(MediaQuery.maybeOf(context)?.highContrast ?? false);
    final sheet = SideSheet(
      backgroundColor: const Color(0x00000000),
      builder: (context) => Stack(
        fit: StackFit.expand,
        children: [
          builder(context),
          // The glass draws no rim of its own; a hairline on the trailing edge
          // keeps the panel from meeting the dimmed page as a hard cut.
          Positioned(
            top: 0,
            bottom: 0,
            right: 0,
            width: 1,
            child: IgnorePointer(
              child: ColoredBox(
                color: scheme.outlineVariant.withValues(alpha: 0.7),
              ),
            ),
          ),
        ],
      ),
    );
    if (!glass) {
      return ColoredBox(color: page, child: sheet);
    }
    return LiquidGlass(
      style: LiquidGlassStyle(
        // High enough that the chat behind turns into soft colour, not
        // readable ghost text (0.74 still let message lines show through), but
        // below opaque so the pane keeps a glass quality on content-rich pages.
        tint: page.withValues(alpha: dark ? 0.9 : 0.86),
        // Thickens the tint where the chat behind is darker, so titles stay
        // readable without raising the tint everywhere.
        contrast: 0.1,
        blur: 30,
        saturation: 1.1,
        refraction: 0,
        bevel: 0,
        rim: 0,
        hairline: 0,
      ),
      borderRadius: BorderRadius.zero,
      shadows: [
        BoxShadow(
          color: scheme.shadow.withValues(alpha: 0.3),
          blurRadius: 36,
          offset: const Offset(8, 0),
        ),
      ],
      child: Stack(
        fit: StackFit.expand,
        children: [
          // A faint lifted sheen under the brand row: it gives the pane a top
          // light and covers the bar title sitting behind it, without turning
          // the whole drawer into a gradient.
          DecoratedBox(
            decoration: BoxDecoration(
              gradient: LinearGradient(
                begin: Alignment.topCenter,
                end: Alignment.bottomCenter,
                colors: [
                  scheme.surfaceBright.withValues(alpha: dark ? 0.06 : 0.12),
                  scheme.surfaceBright.withValues(alpha: 0),
                ],
                stops: const [0, 0.2],
              ),
            ),
          ),
          sheet,
        ],
      ),
    );
  }
}
