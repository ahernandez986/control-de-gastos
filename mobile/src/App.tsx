import { useFonts } from 'expo-font';
import { StatusBar } from 'expo-status-bar';
import { StyleSheet, View } from 'react-native';
import { SafeAreaProvider } from 'react-native-safe-area-context';

import { HealthScreen } from './health/HealthScreen';
import { fonts } from './theme/fonts';
import { colors } from './theme/tokens';

export default function App() {
  const [loaded, error] = useFonts(fonts);

  return (
    <SafeAreaProvider>
      <StatusBar style="dark" />
      {/* Waits for the fonts to avoid a visible change of letter, but never blocks the app if they fail. */}
      {loaded || error ? <HealthScreen /> : <View style={styles.waiting} />}
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({ waiting: { flex: 1, backgroundColor: colors.background } });
