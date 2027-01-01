import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { colors, spacing, typography } from '../theme/tokens';
import { Alert } from '../ui/Alert';
import { Button } from '../ui/Button';
import { announce, useAnnouncement } from '../ui/useAnnouncement';
import type { usePending } from './usePending';
import { pendingSummary } from './pending';

interface Props {
  pending: ReturnType<typeof usePending>;
  onReview: () => void;
  /** When the screen already tells it, with its own button. */
  hideProblem?: boolean;
}

const NOT_CHECKED = 'No pudimos comprobar si tienes compras por revisar.';
const NOT_UPDATED = 'No pudimos actualizar tus compras por revisar.';

/** In Inicio, whatever account it shows: what waits belongs to none of them yet. */
export function PendingAlert({ pending: { data, failure, loading, retry }, onReview, hideProblem }: Props) {
  const [retrying, setRetrying] = useState(false);
  const summary = data && data.count > 0 ? pendingSummary(data) : null;
  const problem = failure && !hideProblem && (data ? NOT_UPDATED : NOT_CHECKED);
  // The button that they pressed disappears, so VoiceOver tells what happens.
  useAnnouncement(retrying && !loading ? (problem || summary || 'No tienes compras por revisar.') : null);
  return (
    <>
      {summary && (
        <Alert text={summary}>
          <Button
            compact
            kind="secondary"
            label="Revisar"
            onPress={onReview}
            spokenLabel="Revisar las compras pendientes"
          />
        </Alert>
      )}
      {problem && (
        <View style={styles.failure}>
          <Text style={styles.note}>{problem}</Text>
          <Button
            compact
            kind="secondary"
            disabled={loading}
            label={loading ? 'Comprobando…' : 'Reintentar'}
            onPress={() => {
              announce('Comprobando tus compras por revisar…');
              setRetrying(true);
              retry();
            }}
            spokenLabel={loading ? 'Comprobando tus compras por revisar' : 'Reintentar las compras por revisar'}
          />
        </View>
      )}
    </>
  );
}

const styles = StyleSheet.create({
  failure: { gap: spacing.compact },
  note: { ...typography.description, color: colors.textMuted },
});
