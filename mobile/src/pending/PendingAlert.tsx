import { StyleSheet, Text, View } from 'react-native';

import { colors, spacing, typography } from '../theme/tokens';
import { Alert } from '../ui/Alert';
import { Button } from '../ui/Button';
import type { usePending } from './usePending';
import { pendingSummary } from './pending';

interface Props {
  pending: ReturnType<typeof usePending>;
  onReview: () => void;
}

/** In Inicio, whatever account it shows: what waits belongs to none of them yet. */
export function PendingAlert({ pending: { data, failure, retry }, onReview }: Props) {
  if (failure) {
    return (
      <View style={styles.failure}>
        <Text style={styles.note}>No pudimos comprobar si tienes compras por revisar.</Text>
        <Button
          compact
          kind="secondary"
          label="Reintentar"
          onPress={retry}
          spokenLabel="Reintentar las compras por revisar"
        />
      </View>
    );
  }
  return data && data.count > 0 ? (
    <Alert text={pendingSummary(data)}>
      <Button compact kind="secondary" label="Revisar" onPress={onReview} spokenLabel="Revisar las compras pendientes" />
    </Alert>
  ) : null;
}

const styles = StyleSheet.create({
  failure: { gap: spacing.compact },
  note: { ...typography.description, color: colors.textMuted },
});
