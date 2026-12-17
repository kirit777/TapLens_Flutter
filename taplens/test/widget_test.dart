import 'package:flutter_test/flutter_test.dart';
import 'package:taplens/main.dart';

void main() {
  testWidgets('TapLens app mounts cleanly', (WidgetTester tester) async {
    await tester.pumpWidget(const TapLensApp());
    expect(find.byType(TapLensApp), findsOneWidget);
  });
}
