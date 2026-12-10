import 'dart:convert';

import 'package:claudroid_ui/bridge/api.dart';
import 'package:claudroid_ui/bridge/events.dart';
import 'package:claudroid_ui/models/remote.dart';
import 'package:claudroid_ui/ui/localizations.dart';
import 'package:claudroid_ui/ui/settings/remote_host_page.dart';
import 'package:claudroid_ui/ui/settings/settings_controller.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:prism_ui/prism_ui.dart';

const _channel = MethodChannel('app.claudroid/bridge');
const _oldUrl = 'https://edge.yousaling.dpdns.org';
const _newUrl = 'https://claudroid.yousaling.dpdns.org';

RemoteHost _host(String tunnelUrl) => RemoteHost(
  id: 'h1',
  name: '开发机',
  baseUrl: 'https://claudroid.example',
  hostName: 'devbox',
  platform: 'linux',
  protocol: 1,
  permissionMode: 'auto',
  tunnel: RemoteTunnelStatus(
    mode: 'named',
    state: 'up',
    url: tunnelUrl,
  ),
);

String _hostsJson(String tunnelUrl) => jsonEncode(
  RemoteHostsState(hosts: [_host(tunnelUrl)]).toJson(),
);

String _tunnelJson(String tunnelUrl) => jsonEncode(
  RemoteTunnelStatus(mode: 'named', state: 'up', url: tunnelUrl).toJson(),
);

Widget _harness(SettingsController controller) => PrismApp(
  builder: (context, child) => ViewScope(
    // Tall enough that the tunnel section is laid out without scrolling.
    size: const Size(400, 4000),
    isMobile: true,
    child: child!,
  ),
  localizationsDelegates: const [ZhUiLocalizations.delegate],
  supportedLocales: const [Locale('zh'), Locale('en')],
  home: RemoteHostDetailPage(controller: controller, hostId: 'h1'),
);

SettingsController _controller() => SettingsController(
  bridge: const Bridge(),
  stateListenable: ValueNotifier<AppState>(
    AppState(hosts: RemoteHostsState(hosts: [_host(_oldUrl)])),
  ),
  onUpdateSettings: (_) async {},
  onToast: (_, {bool isError = false}) {},
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() {
    messenger.setMockMethodCallHandler(_channel, null);
  });

  void sizeSurface(WidgetTester tester) {
    // The default 800×600 test surface keeps the tunnel section below the
    // lazy list's viewport; make the whole page lay out so its rows exist.
    tester.view.physicalSize = const Size(400, 4000);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
  }

  testWidgets('opening a host refreshes a stale tunnel address', (tester) async {
    sizeSurface(tester);
    messenger.setMockMethodCallHandler(_channel, (call) async {
      switch (call.method) {
        case 'hosts.tunnel':
          return <Object?, Object?>{
            'ok': true,
            'tunnelJson': _tunnelJson(_newUrl),
            'hostsJson': _hostsJson(_newUrl),
          };
        case 'hosts.list':
          return <Object?, Object?>{'ok': true, 'hostsJson': _hostsJson(_newUrl)};
        default:
          return <Object?, Object?>{'ok': false, 'error': 'unexpected call'};
      }
    });

    final controller = _controller();
    addTearDown(controller.dispose);
    await tester.pumpWidget(_harness(controller));
    await tester.pumpAndSettle();

    expect(find.text(_oldUrl), findsNothing);
    expect(find.text(_newUrl), findsOneWidget);
  });

  testWidgets('an offline host keeps the cached tunnel address', (tester) async {
    sizeSurface(tester);
    messenger.setMockMethodCallHandler(_channel, (call) async {
      if (call.method == 'hosts.tunnel') {
        return <Object?, Object?>{'ok': false, 'error': '无法连接主机'};
      }
      return <Object?, Object?>{'ok': false, 'error': 'unexpected call'};
    });

    final controller = _controller();
    addTearDown(controller.dispose);
    await tester.pumpWidget(_harness(controller));
    await tester.pumpAndSettle();

    expect(find.text(_oldUrl), findsOneWidget);
  });
}
