import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'screens/home_screen.dart';
import 'screens/intro_permissions_screen.dart';
import 'services/overlay_bridge.dart';
import 'theme/taplens_theme.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(
    const SystemUiOverlayStyle(
      statusBarColor: Colors.transparent,
      statusBarIconBrightness: Brightness.dark,
    ),
  );
  runApp(const TapLensApp());
}

class TapLensApp extends StatelessWidget {
  const TapLensApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'TapLens',
      debugShowCheckedModeBanner: false,
      theme: buildTapLensTheme(),
      home: const _EntryRouter(),
    );
  }
}

class _EntryRouter extends StatefulWidget {
  const _EntryRouter();

  @override
  State<_EntryRouter> createState() => _EntryRouterState();
}

class _EntryRouterState extends State<_EntryRouter> {
  Widget? _initialScreen;

  @override
  void initState() {
    super.initState();
    _resolveStartScreen();
  }

  Future<void> _resolveStartScreen() async {
    final introDone = await OverlayBridge.isIntroCompleted();
    final perms = await OverlayBridge.checkPermissions();
    if (!mounted) return;
    setState(() {
      _initialScreen = (introDone && perms.overlayGranted)
          ? const HomeScreen()
          : const IntroPermissionsScreen();
    });
  }

  @override
  Widget build(BuildContext context) {
    return _initialScreen ??
        const Scaffold(
          backgroundColor: TapLensColors.surface,
          body: Center(
            child: CircularProgressIndicator(color: TapLensColors.primary),
          ),
        );
  }
}
