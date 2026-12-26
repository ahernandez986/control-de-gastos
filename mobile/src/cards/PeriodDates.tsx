import { StyleSheet, Text, View } from 'react-native';

import type { StatementPeriod } from '../api/generated';
import { colors, radius, spacing, typography } from '../theme/tokens';
import { cardDivider } from '../ui/Card';
import { calendarDate } from '../ui/dates';
import { useLargeText } from '../ui/useLargeText';

export const CALENDAR_UNKNOWN = 'Pueden cambiar cuando se publiquen los días inhábiles de ese año.';

interface Props {
  period: StatementPeriod;
  /** "En 6 días", before the date. */
  untilCutoff?: string;
}

/** When the period of an account ends and is paid, inside its card. */
export function PeriodDates({ period, untilCutoff }: Props) {
  const largeText = useLargeText();
  return (
    <>
      <View style={[styles.dates, largeText && styles.stacked, cardDivider]}>
        <DateOf
          label={`Corte${period.confirmed ? '' : ' estimado'}`}
          value={untilCutoff ? `${untilCutoff} · ${calendarDate(period.cutoff)}` : calendarDate(period.cutoff)}
        />
        <DateOf label="Pago estimado" value={calendarDate(period.paymentDue)} />
      </View>
      {!period.calendarKnown && <Text style={[styles.detail, styles.gap]}>{CALENDAR_UNKNOWN}</Text>}
      {period.partial && (
        <Text style={[styles.partial, styles.gap]}>Corte parcial: cuenta desde el {calendarDate(period.start)}.</Text>
      )}
    </>
  );
}

function DateOf({ label, value }: { label: string; value: string }) {
  return (
    <View accessible style={styles.date}>
      <Text style={styles.detail}>{label}</Text>
      <Text style={styles.value}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  dates: { flexDirection: 'row', gap: spacing.compact, paddingVertical: spacing.compact },
  stacked: { flexDirection: 'column' },
  date: { flexGrow: 1, flexShrink: 1, gap: spacing.tiny },
  detail: { ...typography.small, color: colors.textMuted },
  value: { ...typography.bodyStrong, color: colors.text },
  partial: {
    ...typography.small,
    alignSelf: 'flex-start',
    backgroundColor: colors.primarySoft,
    borderRadius: radius.badge,
    color: colors.primaryStrong,
    overflow: 'hidden',
    paddingHorizontal: spacing.small,
    paddingVertical: spacing.tiny,
  },
  gap: { marginBottom: spacing.compact },
});
