import 'package:flutter/material.dart';
import '../models/language_option.dart';
import '../services/overlay_bridge.dart';
import '../theme/taplens_theme.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {
  LanguageOption _sourceLang = LanguageOption.english;
  LanguageOption _targetLang = LanguageOption.hinglish;
  bool _editingTarget = true;

  PermissionStatus _status = const PermissionStatus(
    overlayGranted: false,
    captureReady: false,
    bubbleVisible: false,
  );
  bool _isActive = false;

  LanguagePair get _currentPair =>
      LanguagePair(source: _sourceLang, target: _targetLang);

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _init();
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

  Future<void> _init() async {
    final pair = await OverlayBridge.getSavedLanguagePair();
    final status = await OverlayBridge.checkPermissions();
    if (!mounted) return;
    setState(() {
      _sourceLang = pair.source;
      _targetLang = pair.target;
      _status = status;
      _isActive = status.bubbleVisible;
    });
  }

  Future<void> _refreshStatus() async {
    final status = await OverlayBridge.checkPermissions();
    if (!mounted) return;
    setState(() {
      _status = status;
      _isActive = status.bubbleVisible;
    });
  }

  Future<void> _toggleFloatingService() async {
    if (_isActive) {
      await OverlayBridge.hideBubble();
      setState(() => _isActive = false);
      return;
    }

    final result = await OverlayBridge.showBubble(_currentPair);
    if (result == 'NEED_OVERLAY') {
      await OverlayBridge.requestOverlayPermission();
      await _refreshStatus();
      return;
    }
    if (result == 'NEED_ACCESSIBILITY') {
      await OverlayBridge.requestAccessibilityPermission();
      await _refreshStatus();
      return;
    }
    if (result == 'OK' && mounted) {
      setState(() => _isActive = true);
    }
  }

  Future<void> _selectLanguage(LanguageOption lang) async {
    setState(() {
      if (_editingTarget) {
        if (lang.code == _sourceLang.code) {
          _sourceLang = _targetLang;
        }
        _targetLang = lang;
      } else {
        if (lang.code == _targetLang.code) {
          _targetLang = _sourceLang;
        }
        _sourceLang = lang;
      }
    });
    await OverlayBridge.saveAndSyncLanguages(_currentPair);
  }

  Future<void> _swapLanguages() async {
    setState(() {
      final tmp = _sourceLang;
      _sourceLang = _targetLang;
      _targetLang = tmp;
    });
    await OverlayBridge.saveAndSyncLanguages(_currentPair);
  }

  Future<void> _handleLaunchOrToggle() async {
    if (!_isActive) {
      await _toggleFloatingService();
      return;
    }
    await OverlayBridge.minimizeApp();
  }

  Future<void> _handlePreviewBubbleTap() async {
    final res = await OverlayBridge.openCaptureOverlay(_currentPair);
    if (res == 'NEED_OVERLAY') {
      await OverlayBridge.requestOverlayPermission();
    } else if (res == 'NEED_ACCESSIBILITY') {
      await OverlayBridge.requestAccessibilityPermission();
    }
    await _refreshStatus();
  }

  void _openMoreLanguagesSheet() {
    final activeLang = _editingTarget ? _targetLang : _sourceLang;
    showModalBottomSheet(
      context: context,
      backgroundColor: TapLensColors.surfaceContainerLowest,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (ctx) {
        return SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Center(
                  child: Container(
                    width: 40,
                    height: 4,
                    decoration: BoxDecoration(
                      color: TapLensColors.outlineVariant,
                      borderRadius: BorderRadius.circular(999),
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                Text(
                  _editingTarget
                      ? 'Select translated language (Lang 2)'
                      : 'Select main language (Lang 1)',
                  style: TapLensText.titleLg(),
                ),
                const SizedBox(height: 12),
                Flexible(
                  child: SingleChildScrollView(
                    child: Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: LanguageOption.allLanguages.map((lang) {
                        return _LanguageChip(
                          lang: lang,
                          selected: lang.code == activeLang.code,
                          onTap: () {
                            _selectLanguage(lang);
                            Navigator.of(ctx).pop();
                          },
                        );
                      }).toList(),
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    final activeSelection = _editingTarget ? _targetLang : _sourceLang;
    final displayedChips = List<LanguageOption>.from(LanguageOption.primaryChips);
    if (!displayedChips.any((l) => l.code == activeSelection.code)) {
      displayedChips.add(activeSelection);
    }
    final allReady = _status.allGranted;

    return Scaffold(
      backgroundColor: TapLensColors.surface,
      body: SafeArea(
        child: Stack(
          children: [
            Center(
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 448),
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Padding(
                        padding: const EdgeInsets.only(top: 8),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            Row(
                              children: [
                                Container(
                                  width: 40,
                                  height: 40,
                                  decoration: const BoxDecoration(
                                    color: TapLensColors.primary,
                                    shape: BoxShape.circle,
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
                                ),
                                const SizedBox(width: 10),
                                Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text('TapLens', style: TapLensText.titleLg()),
                                    Text(
                                      'Screen translator',
                                      style: TapLensText.labelMd(
                                        color: TapLensColors.onSurfaceVariant,
                                      ),
                                    ),
                                  ],
                                ),
                              ],
                            ),
                            Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 14,
                                vertical: 7,
                              ),
                              decoration: BoxDecoration(
                                color: TapLensColors.surfaceVariant,
                                borderRadius: BorderRadius.circular(999),
                              ),
                              child: Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  const Icon(
                                    Icons.translate_rounded,
                                    size: 14,
                                    color: TapLensColors.primary,
                                  ),
                                  const SizedBox(width: 5),
                                  Text(
                                    '${_sourceLang.shortCode} ⇄ ${_targetLang.shortCode}',
                                    style: TapLensText.monoSm(
                                      color: TapLensColors.onSurfaceVariant,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),

                      Expanded(
                        child: SingleChildScrollView(
                          padding: const EdgeInsets.symmetric(vertical: 20),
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
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 14,
                                        vertical: 5,
                                      ),
                                      decoration: BoxDecoration(
                                        color: TapLensColors.surfaceContainerLow,
                                        borderRadius: BorderRadius.circular(999),
                                      ),
                                      child: Row(
                                        mainAxisSize: MainAxisSize.min,
                                        children: [
                                          Container(
                                            width: 8,
                                            height: 8,
                                            decoration: BoxDecoration(
                                              color: _isActive
                                                  ? TapLensColors.tertiary
                                                  : TapLensColors.outline,
                                              shape: BoxShape.circle,
                                            ),
                                          ),
                                          const SizedBox(width: 6),
                                          Text(
                                            _isActive
                                                ? 'Floating button is active'
                                                : 'Floating button is paused',
                                            style: TapLensText.labelMd(),
                                          ),
                                        ],
                                      ),
                                    ),
                                    const SizedBox(height: 18),

                                    GestureDetector(
                                      onTap: _toggleFloatingService,
                                      child: AnimatedContainer(
                                        duration: const Duration(milliseconds: 140),
                                        width: 112,
                                        height: 112,
                                        decoration: BoxDecoration(
                                          color: _isActive
                                              ? TapLensColors.primary
                                              : TapLensColors.surfaceContainerHighest,
                                          shape: BoxShape.circle,
                                          boxShadow: _isActive
                                              ? const [
                                                  BoxShadow(
                                                    color: Color(0x33780037),
                                                    blurRadius: 18,
                                                    offset: Offset(0, 8),
                                                  ),
                                                ]
                                              : null,
                                        ),
                                        child: Column(
                                          mainAxisAlignment:
                                              MainAxisAlignment.center,
                                          children: [
                                            Icon(
                                              Icons.translate_rounded,
                                              size: 32,
                                              color: _isActive
                                                  ? TapLensColors.onPrimary
                                                  : TapLensColors.onSurfaceVariant,
                                            ),
                                            const SizedBox(height: 4),
                                            Text(
                                              _isActive ? 'ON' : 'OFF',
                                              style: TapLensText.labelMd(
                                                color: _isActive
                                                    ? TapLensColors.onPrimary
                                                    : TapLensColors
                                                        .onSurfaceVariant,
                                              ),
                                            ),
                                          ],
                                        ),
                                      ),
                                    ),

                                    const SizedBox(height: 18),
                                    Text(
                                      'Ready over any app',
                                      textAlign: TextAlign.center,
                                      style: TapLensText.headlineMd(),
                                    ),
                                    const SizedBox(height: 6),
                                    Text(
                                      'Tap the floating icon to capture screen text without prompts, or type in ${_targetLang.name} to translate back to ${_sourceLang.name}.',
                                      textAlign: TextAlign.center,
                                      style: TapLensText.bodyMd(),
                                    ),
                                  ],
                                ),
                              ),

                              const SizedBox(height: 20),

                              Container(
                                padding: const EdgeInsets.all(22),
                                decoration: BoxDecoration(
                                  color: TapLensColors.surfaceContainerLow,
                                  borderRadius: BorderRadius.circular(24),
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.spaceBetween,
                                      children: [
                                        Text(
                                          'Translation languages',
                                          style: TapLensText.titleLg(),
                                        ),
                                        Container(
                                          padding: const EdgeInsets.symmetric(
                                            horizontal: 10,
                                            vertical: 4,
                                          ),
                                          decoration: BoxDecoration(
                                            color: TapLensColors
                                                .surfaceContainerLowest,
                                            borderRadius:
                                                BorderRadius.circular(999),
                                          ),
                                          child: Text(
                                            '${_sourceLang.shortCode} ⇄ ${_targetLang.shortCode}',
                                            style: TapLensText.monoSm(
                                              color: TapLensColors.primary,
                                            ),
                                          ),
                                        ),
                                      ],
                                    ),
                                    const SizedBox(height: 14),

                                    Row(
                                      children: [
                                        Expanded(
                                          child: _LanguageRoleTab(
                                            roleLabel: 'MAIN (FROM)',
                                            languageName: _sourceLang.name,
                                            selected: !_editingTarget,
                                            onTap: () => setState(
                                              () => _editingTarget = false,
                                            ),
                                          ),
                                        ),
                                        Padding(
                                          padding: const EdgeInsets.symmetric(
                                            horizontal: 8,
                                          ),
                                          child: InkWell(
                                            onTap: _swapLanguages,
                                            borderRadius:
                                                BorderRadius.circular(999),
                                            child: Container(
                                              width: 38,
                                              height: 38,
                                              decoration: const BoxDecoration(
                                                color: TapLensColors
                                                    .surfaceContainerLowest,
                                                shape: BoxShape.circle,
                                              ),
                                              child: const Icon(
                                                Icons.swap_horiz_rounded,
                                                color: TapLensColors.primary,
                                                size: 20,
                                              ),
                                            ),
                                          ),
                                        ),
                                        Expanded(
                                          child: _LanguageRoleTab(
                                            roleLabel: 'TRANSLATE TO',
                                            languageName: _targetLang.name,
                                            selected: _editingTarget,
                                            onTap: () => setState(
                                              () => _editingTarget = true,
                                            ),
                                          ),
                                        ),
                                      ],
                                    ),

                                    const SizedBox(height: 12),
                                    Text(
                                      _editingTarget
                                          ? 'Pick Lang 2 (screen output & reply typing):'
                                          : 'Pick Lang 1 (main chat language):',
                                      style: TapLensText.bodyMd(),
                                    ),
                                    const SizedBox(height: 12),

                                    Wrap(
                                      spacing: 8,
                                      runSpacing: 8,
                                      children: [
                                        ...displayedChips.map((lang) {
                                          return _LanguageChip(
                                            lang: lang,
                                            selected:
                                                lang.code == activeSelection.code,
                                            onTap: () => _selectLanguage(lang),
                                          );
                                        }),
                                        GestureDetector(
                                          onTap: _openMoreLanguagesSheet,
                                          child: Container(
                                            padding: const EdgeInsets.symmetric(
                                              horizontal: 14,
                                              vertical: 9,
                                            ),
                                            decoration: BoxDecoration(
                                              color: TapLensColors
                                                  .surfaceContainerHighest,
                                              borderRadius:
                                                  BorderRadius.circular(999),
                                            ),
                                            child: Row(
                                              mainAxisSize: MainAxisSize.min,
                                              children: [
                                                const Icon(
                                                  Icons.add_rounded,
                                                  size: 14,
                                                  color:
                                                      TapLensColors.onSurface,
                                                ),
                                                const SizedBox(width: 4),
                                                Text(
                                                  'More',
                                                  style: TapLensText.labelMd(),
                                                ),
                                              ],
                                            ),
                                          ),
                                        ),
                                      ],
                                    ),
                                  ],
                                ),
                              ),

                              const SizedBox(height: 20),

                              // Permissions Status Card
                              InkWell(
                                onTap: () async {
                                  if (!_status.overlayGranted) {
                                    await OverlayBridge.requestOverlayPermission();
                                  } else if (!_status.captureReady) {
                                    await OverlayBridge.requestAccessibilityPermission();
                                  }
                                  await _refreshStatus();
                                },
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
                                    mainAxisAlignment:
                                        MainAxisAlignment.spaceBetween,
                                    children: [
                                      Row(
                                        children: [
                                          Container(
                                            width: 40,
                                            height: 40,
                                            decoration: BoxDecoration(
                                              color: allReady
                                                  ? TapLensColors.tertiaryContainer
                                                  : TapLensColors.surfaceVariant,
                                              shape: BoxShape.circle,
                                            ),
                                            child: Icon(
                                              Icons.layers_rounded,
                                              size: 20,
                                              color: allReady
                                                  ? TapLensColors.onTertiaryContainer
                                                  : TapLensColors.primary,
                                            ),
                                          ),
                                          const SizedBox(width: 14),
                                          Column(
                                            crossAxisAlignment:
                                                CrossAxisAlignment.start,
                                            children: [
                                              Text(
                                                'Overlay & instant capture',
                                                style: TapLensText.titleMd(),
                                              ),
                                              Text(
                                                allReady
                                                    ? 'Ready • No repeated popups'
                                                    : !_status.overlayGranted
                                                        ? 'Tap to allow Display over apps'
                                                        : 'Tap to enable TapLens in Accessibility',
                                                style: TapLensText.bodyMd(),
                                              ),
                                            ],
                                          ),
                                        ],
                                      ),
                                      Icon(
                                        allReady
                                            ? Icons.check_circle_rounded
                                            : Icons.arrow_forward_ios_rounded,
                                        color: allReady
                                            ? TapLensColors.tertiary
                                            : TapLensColors.outline,
                                        size: allReady ? 24 : 16,
                                      ),
                                    ],
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),

                      Padding(
                        padding: const EdgeInsets.only(bottom: 8),
                        child: SizedBox(
                          width: double.infinity,
                          child: ElevatedButton(
                            onPressed: _handleLaunchOrToggle,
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
                                const Icon(Icons.open_in_new_rounded, size: 18),
                                const SizedBox(width: 8),
                                Text(
                                  _isActive
                                      ? 'Minimize & use floating button'
                                      : 'Turn on floating button',
                                  style: TapLensText.labelLg(
                                    color: TapLensColors.onPrimary,
                                  ),
                                ),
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

            if (!_isActive)
              Positioned(
                right: 20,
                bottom: 96,
                child: GestureDetector(
                  onTap: _handlePreviewBubbleTap,
                  child: Container(
                    width: 56,
                    height: 56,
                    decoration: BoxDecoration(
                      color: TapLensColors.primary,
                      shape: BoxShape.circle,
                      border: Border.all(
                        color: TapLensColors.surfaceContainerLowest,
                        width: 4,
                      ),
                      boxShadow: const [
                        BoxShadow(
                          color: Color(0x33000000),
                          blurRadius: 14,
                          offset: Offset(0, 6),
                        ),
                      ],
                    ),
                    clipBehavior: Clip.antiAlias,
                    child: Image.asset(
                      'assets/icon/app_icon.png',
                      fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) => const Icon(
                        Icons.translate_rounded,
                        color: TapLensColors.onPrimary,
                        size: 24,
                      ),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}

class _LanguageRoleTab extends StatelessWidget {
  final String roleLabel;
  final String languageName;
  final bool selected;
  final VoidCallback onTap;

  const _LanguageRoleTab({
    required this.roleLabel,
    required this.languageName,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 120),
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        decoration: BoxDecoration(
          color: selected
              ? TapLensColors.primary
              : TapLensColors.surfaceContainerLowest,
          borderRadius: BorderRadius.circular(16),
          border: Border.all(
            color: selected
                ? TapLensColors.primary
                : TapLensColors.outlineVariant,
            width: 1,
          ),
        ),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              roleLabel,
              style: TapLensText.monoSm(
                color: selected
                    ? TapLensColors.onPrimaryContainer
                    : TapLensColors.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 2),
            Text(
              languageName,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TapLensText.titleMd(
                color: selected
                    ? TapLensColors.onPrimary
                    : TapLensColors.onSurface,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _LanguageChip extends StatelessWidget {
  final LanguageOption lang;
  final bool selected;
  final VoidCallback onTap;

  const _LanguageChip({
    required this.lang,
    required this.selected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: AnimatedContainer(
        duration: const Duration(milliseconds: 110),
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 9),
        decoration: BoxDecoration(
          color: selected
              ? TapLensColors.primary
              : TapLensColors.surfaceContainerLowest,
          borderRadius: BorderRadius.circular(999),
          boxShadow: selected
              ? const [
                  BoxShadow(
                    color: Color(0x22780037),
                    blurRadius: 6,
                    offset: Offset(0, 2),
                  ),
                ]
              : null,
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (selected) ...[
              const Icon(
                Icons.check_rounded,
                size: 14,
                color: TapLensColors.onPrimary,
              ),
              const SizedBox(width: 5),
            ],
            Text(
              lang.name,
              style: TapLensText.labelMd(
                color: selected
                    ? TapLensColors.onPrimary
                    : TapLensColors.onSurface,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
