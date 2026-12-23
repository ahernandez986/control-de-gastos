import Receipt from 'lucide-react-native/icons/receipt';
import { StyleSheet, Text } from 'react-native';

import { DemoBanner } from '../session/DemoBanner';
import { colors, spacing, typography } from '../theme/tokens';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';

/** Always empty until the purchases arrive in phase 3. */
export function HomeScreen() {
  return (
    <Screen edges={['top', 'left', 'right']}>
      <DemoBanner />
      <Text accessibilityRole="header" style={styles.title}>
        Tu corte actual
      </Text>
      <StatusView
        announced={false}
        detail="Cuando registres tu primera compra, aquí verás cuánto llevas gastado en el corte."
        icon={Receipt}
        title="Aún no hay compras"
      />
    </Screen>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text, padding: spacing.large, paddingBottom: 0 },
});
