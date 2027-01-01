import CircleAlert from 'lucide-react-native/icons/circle-alert';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import { StyleSheet, Text, View } from 'react-native';

import type { PendingNotification } from '../api/generated';
import { spokenEnding } from '../cards/labels';
import type { Session } from '../session/session';
import { colors, radius, spacing, typography } from '../theme/tokens';
import { BackButton } from '../ui/BackButton';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { recentDate } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useLargeText } from '../ui/useLargeText';
import { useSeen } from '../ui/useSeen';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { REASONS, explanationOf } from './pending';
import { useDiscard, usePending } from './usePending';

const BANKS = { BANAMEX_APP: 'Banamex' } as const;

interface Props {
  session: Session;
  /** What the person has just completed. */
  saved?: { id: string; text: string };
  onBack: () => void;
  onComplete: (id: string) => void;
}

/** What could not be recorded alone, with a single design for every reason. */
export function PendingScreen({ session, saved, onBack, onComplete }: Props) {
  const { data, failure, load, retry } = usePending(session);
  const { discard, discarding, message } = useDiscard(session, load);
  const seen = useSeen(saved?.id);
  const slow = useSlow(discarding !== null);

  if (!data) {
    return (
      <Screen>
        <BackButton onPress={onBack} />
        {failure ? (
          <StatusView tone="danger" {...CONNECTION_MESSAGES[failure]}>
            <Button label="Reintentar" onPress={retry} />
          </StatusView>
        ) : (
          <ConnectingView />
        )}
      </Screen>
    );
  }
  const { count, notifications } = data;
  const askToDiscard = (id: string) =>
    confirm(
      '¿Descartar esta notificación?',
      'No se registrará ni se sumará a tu gasto. No se puede deshacer.',
      'Descartar',
      () => void discard(id),
      true,
    );
  return (
    <FormScreen
      busy={discarding !== null}
      message={
        slow
          ? { text: SLOW_MESSAGE }
          : (message ??
            (failure
              ? { text: 'No pudimos actualizar la lista. Quizá no veas lo más reciente.', failed: true }
              : saved && !seen
                ? { text: saved.text }
                : null))
      }
      onBack={onBack}
    >
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Por revisar
        </Text>
        {count > 0 && <Text style={styles.lead}>No se suman a tu gasto hasta que las completes.</Text>}
      </View>
      {failure && <Button compact kind="secondary" label="Reintentar" onPress={retry} />}
      {count === 0 && (
        <StatusView
          announced={false}
          detail="Aquí verás las notificaciones de tu banco que no se puedan registrar solas."
          icon={CircleCheck}
          title="No tienes compras por revisar"
        />
      )}
      {notifications.map((notification) => (
        <Pending
          disabled={discarding !== null}
          discarding={discarding === notification.id}
          key={notification.id}
          notification={notification}
          onComplete={() => onComplete(notification.id)}
          onDiscard={() => askToDiscard(notification.id)}
        />
      ))}
      {count > notifications.length && (
        <Text style={styles.lead}>
          Aquí están las {notifications.length} más recientes de {count}.
        </Text>
      )}
    </FormScreen>
  );
}

interface PendingProps {
  notification: PendingNotification;
  disabled: boolean;
  discarding: boolean;
  onComplete: () => void;
  onDiscard: () => void;
}

function Pending({ notification, disabled, discarding, onComplete, onDiscard }: PendingProps) {
  const { source, reason, merchant, amount, ending, operatedAt, receivedAt, text } = notification;
  const largeText = useLargeText();
  const { label } = REASONS[reason];
  const when = operatedAt ? recentDate(operatedAt) : `Llegó: ${recentDate(receivedAt)}`;
  // So that VoiceOver tells apart the buttons of each one.
  const name = [merchant, amount && pesos(amount)].filter(Boolean).join(', ') || `${label}, ${when}`;
  return (
    <Card>
      <View style={styles.content}>
        <View accessibilityLabel={label} accessibilityRole="header" accessible style={styles.badge}>
          <CircleAlert color={colors.warning} size={16} strokeWidth={2} />
          <Text style={styles.badgeText}>{label}</Text>
        </View>
        <View
          accessibilityLabel={[merchant, amount && pesos(amount), when, BANKS[source], ending && spokenEnding(ending)]
            .filter(Boolean)
            .join(', ')}
          accessible
          style={styles.known}
        >
          {(merchant || amount) && (
            <View style={[styles.line, largeText && styles.stacked]}>
              <Text style={[styles.merchant, !largeText && styles.grow]}>{merchant ?? 'Sin comercio'}</Text>
              {amount && <Text style={styles.amount}>{pesos(amount)}</Text>}
            </View>
          )}
          <Text style={styles.detail}>
            {when} · {BANKS[source]}
            {ending && ` ••\u00A0${ending}`}
          </Text>
        </View>
        <Text style={styles.explanation}>{explanationOf(notification)}</Text>
        {text && <OriginalText text={text} />}
        <View style={[styles.actions, largeText && styles.stackedActions]}>
          <View style={!largeText && styles.action}>
            <Button
              compact
              disabled={disabled}
              kind="secondary"
              label={discarding ? 'Descartando…' : 'Descartar'}
              onPress={onDiscard}
              spokenLabel={`${discarding ? 'Descartando' : 'Descartar'}: ${name}`}
            />
          </View>
          <View style={!largeText && styles.action}>
            <Button
              compact
              disabled={disabled}
              label="Completar"
              onPress={onComplete}
              spokenLabel={`Completar: ${name}`}
            />
          </View>
        </View>
      </View>
    </Card>
  );
}

/** What the bank wrote, when something has to be read from it. */
export function OriginalText({ text }: { text: string }) {
  return (
    <View accessible style={styles.original}>
      <Text style={styles.originalLabel}>Mensaje del banco</Text>
      <Text style={styles.originalText}>{text}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  content: { gap: spacing.compact, paddingVertical: spacing.compact },
  badge: {
    alignItems: 'center',
    alignSelf: 'flex-start',
    backgroundColor: colors.warningSoft,
    borderRadius: radius.badge,
    flexDirection: 'row',
    gap: spacing.small,
    paddingHorizontal: spacing.small,
    paddingVertical: spacing.tiny,
  },
  badgeText: { ...typography.label, color: colors.warning, flexShrink: 1 },
  known: { gap: spacing.tiny },
  // A long amount goes below the merchant instead of leaving it without room.
  line: { columnGap: spacing.compact, flexDirection: 'row', flexWrap: 'wrap' },
  stacked: { flexDirection: 'column', flexWrap: 'nowrap' },
  // Only in a row: in a column the basis would be a height.
  grow: { flexBasis: 120, flexGrow: 1, flexShrink: 1 },
  merchant: { ...typography.button, color: colors.text },
  amount: { ...typography.button, color: colors.text, fontVariant: ['tabular-nums'] },
  detail: { ...typography.small, color: colors.textMuted },
  explanation: { ...typography.description, color: colors.textMuted },
  original: {
    backgroundColor: colors.neutralSoft,
    borderRadius: radius.control,
    gap: spacing.tiny,
    padding: spacing.compact,
  },
  originalLabel: { ...typography.small, color: colors.textMuted },
  originalText: { ...typography.description, color: colors.text },
  actions: { flexDirection: 'row', gap: spacing.compact },
  stackedActions: { flexDirection: 'column' },
  action: { flex: 1 },
});
