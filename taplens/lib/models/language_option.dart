class LanguageOption {
  final String name;
  final String code;
  final String shortCode;

  const LanguageOption({
    required this.name,
    required this.code,
    String? shortCode,
  }) : shortCode = shortCode ?? code;

  static const LanguageOption english = LanguageOption(name: 'English', code: 'EN');
  static const LanguageOption hinglish = LanguageOption(
    name: 'Hinglish',
    code: 'HINGLISH',
    shortCode: 'HI-EN',
  );

  static const List<LanguageOption> primaryChips = [
    english,
    hinglish,
    LanguageOption(name: 'Hindi', code: 'HI'),
    LanguageOption(name: 'Spanish', code: 'ES'),
    LanguageOption(name: 'Japanese', code: 'JA'),
    LanguageOption(name: 'French', code: 'FR'),
    LanguageOption(name: 'Arabic', code: 'AR'),
  ];

  static const List<LanguageOption> allLanguages = [
    english,
    hinglish,
    LanguageOption(name: 'Hindi', code: 'HI'),
    LanguageOption(name: 'Gujarati', code: 'GU'),
    LanguageOption(name: 'Spanish', code: 'ES'),
    LanguageOption(name: 'Japanese', code: 'JA'),
    LanguageOption(name: 'French', code: 'FR'),
    LanguageOption(name: 'Arabic', code: 'AR'),
    LanguageOption(name: 'German', code: 'DE'),
    LanguageOption(name: 'Chinese', code: 'ZH'),
    LanguageOption(name: 'Korean', code: 'KO'),
    LanguageOption(name: 'Portuguese', code: 'PT'),
    LanguageOption(name: 'Russian', code: 'RU'),
    LanguageOption(name: 'Italian', code: 'IT'),
    LanguageOption(name: 'Turkish', code: 'TR'),
    LanguageOption(name: 'Indonesian', code: 'ID'),
    LanguageOption(name: 'Bengali', code: 'BN'),
    LanguageOption(name: 'Tamil', code: 'TA'),
    LanguageOption(name: 'Telugu', code: 'TE'),
    LanguageOption(name: 'Marathi', code: 'MR'),
    LanguageOption(name: 'Urdu', code: 'UR'),
  ];

  static LanguageOption byCode(String code, {LanguageOption? fallback}) {
    final upper = code.toUpperCase();
    return allLanguages.firstWhere(
      (lang) => lang.code == upper,
      orElse: () => fallback ?? english,
    );
  }
}
