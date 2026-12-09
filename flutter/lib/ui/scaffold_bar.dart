import 'dart:ui' show ImageFilter;

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import 'blur_settings.dart';
import 'glass_controls.dart';

/// The page chrome: a frosted, page-tinted header with the leading control,
/// title and actions on one row. A progressive backdrop blur turns scrolled
/// content passing under the bar into a soft colour wash — heaviest at the
/// status bar, lighter by the title — and the page-tinted scrim keeps the
/// title legible over it; blur and tint both fade out past the bar's foot.
/// This is the app's only hand-built backdrop blur — popups and sheets keep
/// prism_ui's own glass. The bar's icon buttons sit on liquid glass, the
/// material FlClash gives its chrome, and what makes the menu, search and
/// new-chat keys read as controls instead of loose glyphs.
///
/// `preferredSize` stays 72/48 so [PrismScaffold]'s body padding and every
/// page's `contentTopPadding` are unchanged.
class ClaudroidBar extends StatefulWidget implements PreferredSizeWidget {
  const ClaudroidBar({
    super.key,
    required this.isCompact,
    required this.listenable,
    required this.loading,
    this.leading,
    this.title,
    this.actions = const [],
    this.centerTitle = false,
  });

  final bool isCompact;

  final Listenable listenable;
  final ValueListenable<bool> loading;

  final WidgetBuilder? leading;
  final WidgetBuilder? title;
  final List<WidgetBuilder> actions;

  /// Settings uses the reference layout's screen-centred title; chat and home
  /// keep the title beside the menu key so the model capsule stays reachable.
  final bool centerTitle;

  @override
  Size get preferredSize =>
      Size.fromHeight(isCompact ? sheetToolbarHeight : pageToolbarHeight);

  @override
  State<ClaudroidBar> createState() => _ClaudroidBarState();
}

/// The page bar's material: a soft scroll edge effect. A strong blur over the
/// status bar and title gives way to a lighter one that carries past the bar's
/// foot, and a page-tinted scrim — strongest at the very top — keeps the title
/// legible. Each layer fades on its own gradient, so scrolled content melts
/// into the material instead of meeting a flat frosted slab; a single masked
/// blur would ghost a sharp copy of the text under the blurred one.
///
/// The ramps are fractions of the backdrop's height (status bar + toolbar +
/// [_barEdgeFade]). The strong blur holds through the status bar, the light
/// one through the toolbar, and both reach zero below the bar so there is no
/// horizon (`materials.md`, `liquid-glass.md`). The sigmas are the medium
/// level's; [BlurSettings] scales them for the user's choice.
const double _barBlurSigma = 32;
const double _barMidBlurSigma = 20;
const double _barEdgeBlurSigma = 10;
const double _barEdgeFade = 24;
// Three overlapping ramps: the strongest blur holds through the status bar,
// the middle one keeps the title row frosted, and the light one carries past
// the bar's foot. The earlier two-band ramp had already faded the strong blur
// to near zero by the title, so the bar read as a tinted band rather than glass.
const List<double> _barStrongBlurStops = [0, 0.45, 0.86];
const List<double> _barMidBlurStops = [0, 0.62, 0.94];
const List<double> _barSoftBlurStops = [0, 0.78, 1];
const List<double> _barScrimStops = [0, 0.22, 0.58, 0.84, 1];
const List<double> _barScrimAlphas = [0.80, 0.70, 0.56, 0.22, 0];

class _ClaudroidBarState extends State<ClaudroidBar> {
  /// Flutter exposes no reduce-transparency signal; increased contrast is the
  /// platform cue to drop the material for a solid bar (`liquid-glass.md`,
  /// Flutter section).
  bool _opaque = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _opaque = MediaQuery.maybeOf(context)?.highContrast ?? false;
  }

  @override
  Widget build(BuildContext context) {
    return Stack(
      alignment: Alignment.bottomCenter,
      clipBehavior: Clip.none,
      children: [
        ListenableBuilder(
          listenable: widget.listenable,
          builder: (context, _) =>
              widget.isCompact ? _compactBar(context) : _pageBar(context),
        ),
        Positioned(
          left: 0,
          right: 0,
          bottom: -LoadingBar.extent,
          height: LoadingBar.extent,
          child: ValueListenableBuilder(
            valueListenable: widget.loading,
            builder: (_, value, _) => LoadingBar(active: value),
          ),
        ),
      ],
    );
  }

  Widget _compactBar(BuildContext context) {
    final leading = widget.leading?.call(context);
    return _glassButtons(
      context,
      AppBar(
        leading: leading == null ? null : LiquidGlassMorph(child: leading),
        title: widget.title?.call(context),
        actions: [
          for (final action in widget.actions)
            LiquidGlassMorph(child: action(context)),
        ],
        toolbarHeight: sheetToolbarHeight,
      ),
    );
  }

  /// Every bar icon button goes through this theme; FlClash wraps its whole app
  /// bar the same way. Text actions (the model key) keep their text style.
  Widget _glassButtons(BuildContext context, Widget child) {
    return TonalButtonTheme(
      glass: LiquidGlassScope.of(context),
      size: TonalButtonSize.bar,
      child: child,
    );
  }

  Widget _pageBar(BuildContext context) {
    final scheme = context.colorScheme;
    final page = SurfaceLevel.page.colorOf(scheme);
    final blurScale = BlurSettings.of(context).scale;
    final leading = widget.leading;
    final title = widget.title;
    final actions = [for (final action in widget.actions) action(context)];

    return _glassButtons(
      context,
      Stack(
        // The backdrop reaches past the bar's foot to fade out; the default
        // hard-edge clip would cut that band off at the bar's bottom and
        // leave the hard horizon the material exists to avoid.
        clipBehavior: Clip.none,
        children: [
          // Frosted scrim over the whole bar, status bar included: the blur
          // softens whatever scrolls beneath and the translucent page tint
          // keeps the title and icons readable. Both reach a little past the
          // bar's foot and fade there, so the material meets the page without
          // the hard line a clipped blur leaves.
          _backdrop(scheme, blurScale),
          AnnotatedRegion<SystemUiOverlayStyle>(
            value: _overlayStyleOn(page),
            child: SafeArea(
              bottom: false,
              child: SizedBox(
                height: pageToolbarHeight,
                child: IconTheme.merge(
                  data: IconThemeData(color: scheme.onSurfaceVariant, size: 24),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 8),
                    child: Row(
                      children: [
                        if (leading != null)
                          SizedBox(
                            width: 44,
                            height: 44,
                            child: Center(
                              child: LiquidGlassMorph(
                                child: leading(context),
                              ),
                            ),
                          ),
                        if (leading != null && title != null)
                          const SizedBox(width: 4),
                        if (title != null)
                          Expanded(
                            child: Padding(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 6,
                              ),
                              child: widget.centerTitle
                                  ? Center(
                                      child: MediaQuery.withClampedTextScaling(
                                        maxScaleFactor: 1.34,
                                        child: DefaultTextStyle(
                                          style: AppTextStyle.title3
                                              .of(context)
                                              .copyWith(
                                                color: scheme.onSurface,
                                              ),
                                          softWrap: false,
                                          overflow: TextOverflow.ellipsis,
                                          child: Semantics(
                                            namesRoute: true,
                                            header: true,
                                            child: title(context),
                                          ),
                                        ),
                                      ),
                                    )
                                  : Align(
                                      alignment:
                                          AlignmentDirectional.centerStart,
                                      child: MediaQuery.withClampedTextScaling(
                                        maxScaleFactor: 1.34,
                                        child: DefaultTextStyle(
                                          style: AppTextStyle.title3
                                              .of(context)
                                              .copyWith(
                                                color: scheme.onSurface,
                                              ),
                                          softWrap: false,
                                          overflow: TextOverflow.ellipsis,
                                          child: Semantics(
                                            namesRoute: true,
                                            header: true,
                                            child: title(context),
                                          ),
                                        ),
                                      ),
                                    ),
                            ),
                          ),
                        for (final action in actions) ...[
                          const SizedBox(width: 4),
                          LiquidGlassMorph(child: action),
                        ],
                        // Keep a centred title truly centred when there is no
                        // trailing action to balance the back key.
                        if (widget.centerTitle &&
                            leading != null &&
                            actions.isEmpty)
                          const SizedBox(width: 44),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  /// The bar's functional layer. Three blur bands, a top sheen and a scrim
  /// fade out below the bar's foot, so scrolled content has no hard horizon
  /// where the material stops. [blurScale] comes from the app-wide
  /// [BlurSettings].
  Widget _backdrop(ColorScheme scheme, double blurScale) {
    final page = SurfaceLevel.page.colorOf(scheme);
    if (_opaque) {
      return Positioned.fill(
        child: IgnorePointer(child: ColoredBox(color: page)),
      );
    }
    return Positioned(
      left: 0,
      right: 0,
      top: 0,
      bottom: -_barEdgeFade,
      child: IgnorePointer(
        child: ClipRect(
          child: Stack(
            fit: StackFit.expand,
            children: [
              _blurBand(
                sigma: _barBlurSigma * blurScale,
                stops: _barStrongBlurStops,
              ),
              _blurBand(
                sigma: _barMidBlurSigma * blurScale,
                stops: _barMidBlurStops,
              ),
              _blurBand(
                sigma: _barEdgeBlurSigma * blurScale,
                stops: _barSoftBlurStops,
              ),
              // A faint top sheen: the page tint alone is the same paper as the
              // body, so without a lifted highlight the material can still read
              // as a flat band. SurfaceBright is the scheme's lightest surface
              // in both modes, so this stays on the semantic palette.
              DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [
                      scheme.surfaceBright.withValues(alpha: 0.24),
                      scheme.surfaceBright.withValues(alpha: 0),
                    ],
                    stops: const [0, 0.5],
                  ),
                ),
              ),
              DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    colors: [
                      for (final alpha in _barScrimAlphas)
                        page.withValues(alpha: alpha),
                    ],
                    stops: _barScrimStops,
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }

  /// One band of the progressive blur: the backdrop at [sigma], masked by a
  /// white-to-transparent ramp so it is fully present at the top and gone by
  /// the last stop.
  ///
  /// The ramp is painted *inside* the [BackdropFilter]'s layer, not wrapped
  /// around it. A [ShaderMask] around a [BackdropFilter] opens a save layer
  /// first, and the filter then samples that empty layer instead of the page:
  /// the blurred band becomes fully transparent and the bar keeps only its
  /// tint, so the blur strength setting does nothing. Painting the ramp with
  /// [BlendMode.dstIn] into the filter's own layer masks the already-filtered
  /// backdrop in place.
  Widget _blurBand({required double sigma, required List<double> stops}) {
    return BackdropFilter(
      filter: ImageFilter.blur(sigmaX: sigma, sigmaY: sigma),
      child: CustomPaint(
        size: Size.infinite,
        painter: _BlurBandMaskPainter(stops),
      ),
    );
  }
}

/// Paints one progressive-blur band's alpha ramp into the enclosing
/// [BackdropFilter]'s save layer, masking the filtered backdrop in place.
class _BlurBandMaskPainter extends CustomPainter {
  const _BlurBandMaskPainter(this.stops);

  /// The white-to-transparent ramp's stops, as fractions of the band height.
  final List<double> stops;

  static const _colors = [
    Color(0xFFFFFFFF),
    Color(0xFFFFFFFF),
    Color(0x00FFFFFF),
  ];

  @override
  void paint(Canvas canvas, Size size) {
    final bounds = Offset.zero & size;
    canvas.drawRect(
      bounds,
      Paint()
        ..blendMode = BlendMode.dstIn
        ..shader = LinearGradient(
          begin: Alignment.topCenter,
          end: Alignment.bottomCenter,
          colors: _colors,
          stops: stops,
        ).createShader(bounds),
    );
  }

  @override
  bool shouldRepaint(_BlurBandMaskPainter oldDelegate) =>
      !listEquals(oldDelegate.stops, stops);
}

SystemUiOverlayStyle _overlayStyleOn(Color color) {
  final luminance = color.computeLuminance();
  final style = (luminance + 0.05) * (luminance + 0.05) > 0.15
      ? SystemUiOverlayStyle.dark
      : SystemUiOverlayStyle.light;
  return SystemUiOverlayStyle(
    statusBarColor: const Color(0x00000000),
    statusBarBrightness: style.statusBarBrightness,
    statusBarIconBrightness: style.statusBarIconBrightness,
    systemStatusBarContrastEnforced: style.systemStatusBarContrastEnforced,
  );
}
