import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';

class TapLensColors {
  static const Color primary = Color(0xFF780037);
  static const Color onPrimary = Color(0xFFFFFFFF);
  static const Color primaryContainer = Color(0xFF9D174D);
  static const Color onPrimaryContainer = Color(0xFFFFAFC2);

  static const Color secondary = Color(0xFF9B4500);
  static const Color onSecondary = Color(0xFFFFFFFF);

  static const Color tertiary = Color(0xFF004519);
  static const Color onTertiary = Color(0xFFFFFFFF);
  static const Color tertiaryContainer = Color(0xFF005F25);
  static const Color onTertiaryContainer = Color(0xFF85D78F);

  static const Color surface = Color(0xFFFAF9FB);
  static const Color surfaceContainerLowest = Color(0xFFFFFFFF);
  static const Color surfaceContainerLow = Color(0xFFF4F3F5);
  static const Color surfaceContainer = Color(0xFFEEEDEF);
  static const Color surfaceContainerHigh = Color(0xFFE9E8EA);
  static const Color surfaceContainerHighest = Color(0xFFE3E2E4);

  static const Color onSurface = Color(0xFF1A1C1D);
  static const Color surfaceVariant = Color(0xFFFBDAE0);
  static const Color onSurfaceVariant = Color(0xFF574146);
  static const Color outline = Color(0xFF8B7076);
  static const Color outlineVariant = Color(0xFFDEBFC4);

  static const Color inverseSurface = Color(0xFF2F3032);
  static const Color inverseOnSurface = Color(0xFFF1F0F2);
  static const Color inversePrimary = Color(0xFFFFB1C3);
}

class TapLensText {
  static TextStyle headlineMd({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.plusJakartaSans(
        fontSize: 22,
        height: 28 / 22,
        letterSpacing: -0.15,
        fontWeight: FontWeight.w600,
        color: color,
      );

  static TextStyle titleLg({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.plusJakartaSans(
        fontSize: 18,
        height: 24 / 18,
        fontWeight: FontWeight.w600,
        color: color,
      );

  static TextStyle titleMd({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.instrumentSans(
        fontSize: 16,
        height: 22 / 16,
        fontWeight: FontWeight.w600,
        color: color,
      );

  static TextStyle bodyLg({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.instrumentSans(
        fontSize: 16,
        height: 24 / 16,
        fontWeight: FontWeight.w400,
        color: color,
      );

  static TextStyle bodyMd({Color color = TapLensColors.onSurfaceVariant}) =>
      GoogleFonts.instrumentSans(
        fontSize: 14,
        height: 20 / 14,
        fontWeight: FontWeight.w400,
        color: color,
      );

  static TextStyle labelLg({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.instrumentSans(
        fontSize: 14,
        height: 20 / 14,
        letterSpacing: 0.1,
        fontWeight: FontWeight.w600,
        color: color,
      );

  static TextStyle labelMd({Color color = TapLensColors.onSurface}) =>
      GoogleFonts.instrumentSans(
        fontSize: 12,
        height: 16 / 12,
        letterSpacing: 0.2,
        fontWeight: FontWeight.w600,
        color: color,
      );

  static TextStyle monoSm({Color color = TapLensColors.onSurfaceVariant}) =>
      GoogleFonts.splineSansMono(
        fontSize: 11,
        height: 14 / 11,
        letterSpacing: 0.5,
        fontWeight: FontWeight.w600,
        color: color,
      );
}

ThemeData buildTapLensTheme() {
  return ThemeData(
    useMaterial3: true,
    scaffoldBackgroundColor: TapLensColors.surface,
    colorScheme: const ColorScheme.light(
      primary: TapLensColors.primary,
      onPrimary: TapLensColors.onPrimary,
      primaryContainer: TapLensColors.primaryContainer,
      onPrimaryContainer: TapLensColors.onPrimaryContainer,
      secondary: TapLensColors.secondary,
      onSecondary: TapLensColors.onSecondary,
      tertiary: TapLensColors.tertiary,
      onTertiary: TapLensColors.onTertiary,
      tertiaryContainer: TapLensColors.tertiaryContainer,
      onTertiaryContainer: TapLensColors.onTertiaryContainer,
      surface: TapLensColors.surface,
      onSurface: TapLensColors.onSurface,
      surfaceContainerHighest: TapLensColors.surfaceContainerHighest,
      onSurfaceVariant: TapLensColors.onSurfaceVariant,
      outline: TapLensColors.outline,
      outlineVariant: TapLensColors.outlineVariant,
    ),
    textTheme: GoogleFonts.instrumentSansTextTheme(),
  );
}
