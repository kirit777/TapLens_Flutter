import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../models/language_option.dart';

class PermissionStatus {
  final bool overlayGranted;
  final bool captureReady;
  final bool bubbleVisible;

  const PermissionStatus({
    required this.overlayGranted,
    required this.captureReady,
    required this.bubbleVisible,
  });

  int get allowedCount => (overlayGranted ? 1 : 0) + (captureReady ? 1 : 0);
  bool get allGranted => overlayGranted && captureReady;
}

class LanguagePair {
  final LanguageOption source;
  final LanguageOption target;

  const LanguagePair({required this.source, required this.target});
}

class OverlayBridge {
  static const MethodChannel _channel =
      MethodChannel('com.taplens.taplens/overlay');

  static const String _prefSourceCode = 'source_lang_code';
  static const String _prefTargetCode = 'selected_lang_code';
  static const String _prefIntroDone = 'intro_completed';

  static Future<PermissionStatus> checkPermissions() async {
    try {
      final res = await _channel.invokeMapMethod<String, dynamic>('checkPermissions');
      return PermissionStatus(
        overlayGranted: res?['overlay'] == true,
        captureReady: res?['accessibility'] == true,
        bubbleVisible: res?['bubbleVisible'] == true,
      );
    } catch (_) {
      return const PermissionStatus(
        overlayGranted: false,
        captureReady: false,
        bubbleVisible: false,
      );
    }
  }

  static Future<bool> requestOverlayPermission() async {
    try {
      final res = await _channel.invokeMethod<bool>('requestOverlayPermission');
      return res == true;
    } catch (_) {
      return false;
    }
  }

  static Future<bool> requestAccessibilityPermission() async {
    try {
      await _channel.invokeMethod('requestNotificationPermission');
      final res = await _channel.invokeMethod<bool>('requestAccessibilityPermission');
      return res == true;
    } catch (_) {
      return false;
    }
  }

  static Map<String, String> _pairArgs(LanguagePair pair) => {
        'sourceCode': pair.source.code,
        'sourceName': pair.source.name,
        'targetCode': pair.target.code,
        'targetName': pair.target.name,
      };

  static Future<String> showBubble(LanguagePair pair) async {
    try {
      final res = await _channel.invokeMethod<String>('showBubble', _pairArgs(pair));
      return res ?? 'ERR';
    } catch (_) {
      return 'ERR';
    }
  }

  static Future<void> hideBubble() async {
    try {
      await _channel.invokeMethod('hideBubble');
    } catch (_) {}
  }

  static Future<String> openCaptureOverlay(LanguagePair pair) async {
    try {
      final res = await _channel.invokeMethod<String>(
        'openCaptureOverlay',
        _pairArgs(pair),
      );
      return res ?? 'ERR';
    } catch (_) {
      return 'ERR';
    }
  }

  static Future<void> saveAndSyncLanguages(LanguagePair pair) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_prefSourceCode, pair.source.code);
    await prefs.setString(_prefTargetCode, pair.target.code);
    try {
      await _channel.invokeMethod('updateLanguages', _pairArgs(pair));
    } catch (_) {}
  }

  static Future<LanguagePair> getSavedLanguagePair() async {
    final prefs = await SharedPreferences.getInstance();
    final source = LanguageOption.byCode(
      prefs.getString(_prefSourceCode) ?? LanguageOption.english.code,
      fallback: LanguageOption.english,
    );
    final target = LanguageOption.byCode(
      prefs.getString(_prefTargetCode) ?? LanguageOption.hinglish.code,
      fallback: LanguageOption.hinglish,
    );
    return LanguagePair(source: source, target: target);
  }

  static Future<bool> isIntroCompleted() async {
    final prefs = await SharedPreferences.getInstance();
    return prefs.getBool(_prefIntroDone) ?? false;
  }

  static Future<void> setIntroCompleted(bool value) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_prefIntroDone, value);
  }

  static Future<void> minimizeApp() async {
    try {
      await _channel.invokeMethod('minimizeApp');
    } catch (_) {}
  }
}
