import 'package:flutter/material.dart';
import '../models/language_option.dart';
import '../services/overlay_bridge.dart';
import '../theme/taplens_theme.dart';
import 'home_screen.dart';

class IntroPermissionsScreen extends StatefulWidget {
  const IntroPermissionsScreen({super.key});

  @override
  State<IntroPermissionsScreen> createState() => _IntroPermissionsScreenState();
}

class _IntroPermissionsScreenState extends State<IntroPermissionsScreen>
    with WidgetsBindingObserver {
  PermissionStatus _status = const PermissionStatus(
    overlayGranted: false,
    captureReady: false,
    bubbleVisible: false,
  );
  LanguagePair _savedPair = const LanguagePair(
    source: LanguageOption.english,
    target: LanguageOption.hinglish,
  );

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refreshStatus();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _refreshStatus();
    }
  }

  Future<void> _refreshStatus() async {
    final status = await OverlayBridge.checkPermissions();
    final pair = await OverlayBridge.getSavedLanguagePair();
    if (!mounted) return;
    setState(() {
      _status = status;
      _savedPair = pair;
    });
  }

  Future<void> _handleOverlayToggle() async {
    if (_status.overlayGranted) return;
    await OverlayBridge.requestOverlayPermission();
    await _refreshStatus();
  }

  Future<void> _handleCaptureToggle() async {
    if (_status.captureReady) return;
    await OverlayBridge.requestAccessibilityPermission();
    await _refreshStatus();
  }

  Future<void> _handleContinue() async {
    if (!_status.overlayGranted) {
      await OverlayBridge.requestOverlayPermission();
      await _refreshStatus();
      return;
    }
    if (!_status.captureReady) {
      await OverlayBridge.requestAccessibilityPermission();
      await _refreshStatus();
    }

    await OverlayBridge.showBubble(_savedPair);
    await OverlayBridge.setIntroCompleted(true);
    if (!mounted) return;
    Navigator.of(context).pushReplacement(
      MaterialPageRoute(builder: (_) => const HomeScreen()),
    );
  }

  @override
  Widget build(BuildContext context) {
    final allowed = _status.allowedCount;
    final allAllowed = _status.allGranted;

    return Scaffold(
      backgroundColor: TapLensColors.surface,
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 448),
            child: Padding(
              padding: const EdgeInsets.all(20),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  // Top Brand Header
                  Padding(
                    padding: const EdgeInsets.only(top: 8),
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            const _BrandLogoCircle(size: 40),
                            const SizedBox(width: 8),
                            Text('TapLens', style: TapLensText.titleLg()),
                          ],
                        ),
                        AnimatedContainer(
                          duration: const Duration(milliseconds: 180),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 16,
                            vertical: 6,
                          ),
                          decoration: BoxDecoration(
                            color: allAllowed
                                ? TapLensColors.tertiaryContainer
                                : TapLensColors.surfaceVariant,
                            borderRadius: BorderRadius.circular(999),
                          ),
                          child: Text(
                            '$allowed / 2 ALLOWED',
                            style: TapLensText.monoSm(
                              color: allAllowed
                                  ? TapLensColors.onTertiaryContainer
                                  : TapLensColors.onSurfaceVariant,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),

                  // Main Content
                  Expanded(
                    child: SingleChildScrollView(
                      padding: const EdgeInsets.symmetric(vertical: 24),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Container(
                            padding: const EdgeInsets.all(24),
                            decoration: BoxDecoration(
                              color: TapLensColors.surfaceContainerLowest,
                              borderRadius: BorderRadius.circular(24),
                              boxShadow: const [
                                BoxShadow(
                                  color: Color(0x0D000000),
                                  blurRadius: 10,
                                  offset: Offset(0, 2),
                                ),
                              ],
                            ),
                            child: Column(
                              children: [
                                Row(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Container(
                                      width: 48,
                                      height: 48,
                                      decoration: const BoxDecoration(
                                        color: TapLensColors.surfaceVariant,
                                        shape: BoxShape.circle,
                                      ),
                                      child: const Icon(
                                        Icons.translate_rounded,
                                        color: TapLensColors.primary,
                                        size: 24,
                                      ),
                                    ),
                                    const SizedBox(width: 16),
                                    Expanded(
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            'Translate any app in one tap',
                                            style: TapLensText.headlineMd(),
                                          ),
                                          const SizedBox(height: 4),
                                          Text(
                                            'Tap the floating circular button to capture screen text or type a quick reply and copy it instantly.',
                                            style: TapLensText.bodyMd(),
                                          ),
                                        ],
                                      ),
                                    ),
                                  ],
                                ),
                                const SizedBox(height: 16),
                                Container(
                                  padding: const EdgeInsets.all(16),
                                  decoration: BoxDecoration(
                                    color: TapLensColors.surfaceContainerLow,
                                    borderRadius: BorderRadius.circular(16),
                                  ),
                                  child: const Row(
                                    children: [
                                      Expanded(
                                        child: _FlowStep(
                                          icon: Icons.touch_app_rounded,
                                          label: 'Tap bubble',
                                          highlighted: true,
                                        ),
                                      ),
                                      Expanded(
                                        child: _FlowStep(
                                          icon: Icons.crop_free_rounded,
                                          label: 'Capture or type',
                                        ),
                                      ),
                                      Expanded(
                                        child: _FlowStep(
                                          icon: Icons.content_copy_rounded,
                                          label: 'Copy output',
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                          ),

                          const SizedBox(height: 24),

                          Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 4),
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  'Permissions needed',
                                  style: TapLensText.titleLg(),
                                ),
                                const SizedBox(height: 4),
                                Text(
                                  'Allow these permissions so the floating button works over other apps without running screen recording in the background.',
                                  style: TapLensText.bodyMd(),
                                ),
                              ],
                            ),
                          ),

                          const SizedBox(height: 16),

                          _PermissionCard(
                            icon: Icons.layers_rounded,
                            title: 'Display over apps',
                            description:
                                'Keeps the floating circular button accessible on top of any app.',
                            value: _status.overlayGranted,
                            onTap: _handleOverlayToggle,
                          ),

                          const SizedBox(height: 16),

                          _PermissionCard(
                            icon: Icons.screenshot_monitor_rounded,
                            title: 'On-demand screen capture',
                            description:
                                'Enable TapLens once in Accessibility. Zero screen recording and no repeated popups.',
                            value: _status.captureReady,
                            onTap: _handleCaptureToggle,
                          ),

                          const SizedBox(height: 16),

                          Padding(
                            padding: const EdgeInsets.symmetric(horizontal: 8),
                            child: Row(
                              children: [
                                const Icon(
                                  Icons.verified_user_rounded,
                                  color: TapLensColors.tertiary,
                                  size: 18,
                                ),
                                const SizedBox(width: 8),
                                Expanded(
                                  child: Text(
                                    'Nothing is recorded while idle or after closing the popup.',
                                    style: TapLensText.bodyMd(),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),

                  // Footer CTA Button
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: SizedBox(
                      width: double.infinity,
                      child: ElevatedButton(
                        onPressed: _handleContinue,
                        style: ElevatedButton.styleFrom(
                          backgroundColor: TapLensColors.primary,
                          foregroundColor: TapLensColors.onPrimary,
                          elevation: 1,
                          padding: const EdgeInsets.symmetric(
                            horizontal: 24,
                            vertical: 15,
                          ),
                          shape: const StadiumBorder(),
                        ),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            Text(
                              allAllowed
                                  ? 'Continue to TapLens'
                                  : 'Allow permissions & continue',
                              style: TapLensText.labelLg(
                                color: TapLensColors.onPrimary,
                              ),
                            ),
                            const SizedBox(width: 8),
                            const Icon(Icons.arrow_forward_rounded, size: 18),
                          ],
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _BrandLogoCircle extends StatelessWidget {
  final double size;
  const _BrandLogoCircle({required this.size});

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      decoration: const BoxDecoration(
        color: TapLensColors.primary,
        shape: BoxShape.circle,
        boxShadow: [
          BoxShadow(
            color: Color(0x1A000000),
            blurRadius: 6,
            offset: Offset(0, 2),
          ),
        ],
      ),
      clipBehavior: Clip.antiAlias,
      child: Image.asset(
        'assets/icon/app_icon.png',
        fit: BoxFit.cover,
        errorBuilder: (_, __, ___) => const Icon(
          Icons.center_focus_strong_rounded,
          color: TapLensColors.onPrimary,
          size: 20,
        ),
      ),
    );
  }
}

class _FlowStep extends StatelessWidget {
  final IconData icon;
  final String label;
  final bool highlighted;

  const _FlowStep({
    required this.icon,
    required this.label,
    this.highlighted = false,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Container(
          width: 36,
          height: 36,
          decoration: BoxDecoration(
            color: highlighted
                ? TapLensColors.primary
                : TapLensColors.surfaceContainerLowest,
            shape: BoxShape.circle,
            boxShadow: highlighted
                ? null
                : const [
                    BoxShadow(
                      color: Color(0x0D000000),
                      blurRadius: 4,
                      offset: Offset(0, 1),
                    ),
                  ],
          ),
          child: Icon(
            icon,
            size: 18,
            color: highlighted
                ? TapLensColors.onPrimary
                : TapLensColors.primary,
          ),
        ),
        const SizedBox(height: 6),
        Text(
          label,
          textAlign: TextAlign.center,
          style: TapLensText.labelMd(),
        ),
      ],
    );
  }
}

class _PermissionCard extends StatelessWidget {
  final IconData icon;
  final String title;
  final String description;
  final bool value;
  final VoidCallback onTap;

  const _PermissionCard({
    required this.icon,
    required this.title,
    required this.description,
    required this.value,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(24),
      child: Container(
        padding: const EdgeInsets.all(16),
        decoration: BoxDecoration(
          color: TapLensColors.surfaceContainerLowest,
          borderRadius: BorderRadius.circular(24),
          boxShadow: const [
            BoxShadow(
              color: Color(0x0D000000),
              blurRadius: 8,
              offset: Offset(0, 2),
            ),
          ],
        ),
        child: Row(
          children: [
            Container(
              width: 40,
              height: 40,
              decoration: const BoxDecoration(
                color: TapLensColors.surfaceVariant,
                shape: BoxShape.circle,
              ),
              child: Icon(icon, color: TapLensColors.primary, size: 20),
            ),
            const SizedBox(width: 14),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(title, style: TapLensText.titleMd()),
                  const SizedBox(height: 3),
                  Text(description, style: TapLensText.bodyMd()),
                ],
              ),
            ),
            const SizedBox(width: 12),
            _TapLensSwitch(value: value),
          ],
        ),
      ),
    );
  }
}

class _TapLensSwitch extends StatelessWidget {
  final bool value;
  const _TapLensSwitch({required this.value});

  @override
  Widget build(BuildContext context) {
    return AnimatedContainer(
      duration: const Duration(milliseconds: 120),
      width: 56,
      height: 32,
      padding: const EdgeInsets.all(4),
      decoration: BoxDecoration(
        color: value
            ? TapLensColors.primary
            : TapLensColors.surfaceContainerHighest,
        borderRadius: BorderRadius.circular(999),
      ),
      child: AnimatedAlign(
        duration: const Duration(milliseconds: 120),
        alignment: value ? Alignment.centerRight : Alignment.centerLeft,
        child: Container(
          width: 24,
          height: 24,
          decoration: BoxDecoration(
            color: value ? TapLensColors.onPrimary : TapLensColors.outline,
            shape: BoxShape.circle,
          ),
        ),
      ),
    );
  }
}
