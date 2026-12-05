import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:claudroid_ui/ui/blur_settings.dart';
import 'package:claudroid_ui/ui/settings/settings_widgets.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prism_ui/prism_ui.dart';

/// The bar's blur is painted by a [BackdropFilter] whose mask lives *inside*
/// its layer. Wrapping the filter in a [ShaderMask] (the obvious widget-based
/// approach) makes the filter sample an empty save layer instead of the page,
/// so the whole band turns transparent and the blur-strength setting stops
/// doing anything. This test renders high-contrast stripes under the bar and
/// fails if the bar region is not actually blurred.
void main() {
  testWidgets('the page bar blurs the content that scrolls under it', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(400, 800);
    addTearDown(tester.view.reset);

    const boundaryKey = ValueKey('bar-boundary');
    await tester.pumpWidget(
      PrismApp(
        home: ViewScope(
          size: const Size(400, 800),
          isMobile: true,
          child: BlurSettings(
            level: BlurLevel.strong,
            child: RepaintBoundary(
              key: boundaryKey,
              child: SettingsScaffold(
                title: '',
                listenable: ChangeNotifier(),
                body: const CustomPaint(
                  size: Size.infinite,
                  painter: _StripePainter(),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));

    final boundary = tester.renderObject<RenderRepaintBoundary>(
      find.byKey(boundaryKey),
    );
    expect(tester.getTopLeft(find.byKey(boundaryKey)), Offset.zero);

    final bytes = await tester.runAsync(() async {
      final image = await boundary.toImage(pixelRatio: 1);
      final data = await image.toByteData(format: ui.ImageByteFormat.rawRgba);
      image.dispose();
      return data;
    });
    expect(bytes, isNotNull);
    final pixels = bytes!.buffer.asUint8List();
    const width = 400;

    /// The bar occupies the first 72 logical pixels; keep clear of the back
    /// button on the left and sample the middle of a row the blur covers.
    final jump = _maxAdjacentLuminanceJump(pixels, width, row: 20, from: 120);
    expect(
      jump,
      lessThan(10),
      reason: 'sharp stripes under the bar mean the backdrop blur is not '
          'painting (its mask probably escaped the filter layer)',
    );

    // The same stripes below the bar stay sharp, proving the sample rows see
    // the pattern at all.
    final below = _maxAdjacentLuminanceJump(pixels, width, row: 120, from: 120);
    expect(below, greaterThan(60));
  });
}

/// Largest luminance step between neighbouring pixels of one row, which a
/// blurred stripe pattern cannot produce.
double _maxAdjacentLuminanceJump(
  Uint8List pixels,
  int width, {
  required int row,
  required int from,
}) {
  var jump = 0.0;
  var previous = _luminanceAt(pixels, width, from, row);
  for (var x = from + 1; x < width - 120; x++) {
    final value = _luminanceAt(pixels, width, x, row);
    final delta = (value - previous).abs();
    if (delta > jump) jump = delta;
    previous = value;
  }
  return jump;
}

double _luminanceAt(Uint8List pixels, int width, int x, int y) {
  final index = (y * width + x) * 4;
  return 0.2126 * pixels[index] +
      0.7152 * pixels[index + 1] +
      0.0722 * pixels[index + 2];
}

class _StripePainter extends CustomPainter {
  const _StripePainter();

  @override
  void paint(Canvas canvas, Size size) {
    const stripe = 16.0;
    final paint = Paint();
    var dark = true;
    for (var x = 0.0; x < size.width; x += stripe) {
      paint.color = dark ? const Color(0xFF000000) : const Color(0xFFFFFFFF);
      canvas.drawRect(Rect.fromLTWH(x, 0, stripe, size.height), paint);
      dark = !dark;
    }
  }

  @override
  bool shouldRepaint(_StripePainter oldDelegate) => false;
}
