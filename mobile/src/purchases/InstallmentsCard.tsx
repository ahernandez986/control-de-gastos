import { Pressable, StyleSheet, Switch, Text, View } from 'react-native';

import type { InstallmentMonths, InstallmentOption, InstallmentProgress, TransactionDetail } from '../api/generated';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { calendarDate, dateRange } from '../ui/dates';
import { pesos } from '../ui/money';
import { useAnnouncement } from '../ui/useAnnouncement';

/** What the person chose and has not saved. */
export interface PlanChoice {
  on: boolean;
  /** Null until they choose one. */
  months: InstallmentMonths | null;
}

/** Whether there is something to spread, or a term to correct. */
export const canHavePlan = ({ transaction, installmentOptions, refundable }: TransactionDetail): boolean =>
  installmentOptions !== undefined &&
  installmentOptions.length > 0 &&
  (transaction.installments !== undefined || refundable !== '0.00');

const spreadOver = ({ months, amount, lastAmount }: InstallmentOption) =>
  `${months} mensualidades.${lastAmount === amount ? '' : ` La última es de ${pesos(lastAmount)}.`}`;

const between = ({ firstCutoff, lastCutoff }: InstallmentOption) =>
  `Del corte del ${calendarDate(firstCutoff)} al del ${calendarDate(lastCutoff)} (fecha estimada).`;

function progressOf({ charged, pending }: InstallmentProgress, months: number): string {
  if (charged === 0) {
    // The person moved the purchase to the next period.
    return 'La primera cuenta en el siguiente corte.';
  }
  return pending === '0.00'
    ? `Ya contaron las ${months} mensualidades.`
    : `${charged === 1 ? 'Va' : 'Van'} ${charged} de ${months} mensualidades. Después del corte actual faltan ${pesos(pending)}.`;
}

interface Props {
  detail: TransactionDetail;
  /** Null while what is seen is what is saved. */
  draft: PlanChoice | null;
  saving: boolean;
  disabled: boolean;
  onChange: (draft: PlanChoice) => void;
  onCancel: () => void;
  /** Null for a single payment. */
  onSave: (months: InstallmentMonths | null) => void;
}

/** Spreads a purchase over months. Nothing is sent until the person saves. */
export function InstallmentsCard({ detail, draft, saving, disabled, onChange, onCancel, onSave }: Props) {
  const { transaction, period, installmentOptions = [], installmentProgress, refundable } = detail;
  const saved = transaction.installments ?? null;
  const { on, months } = draft ?? { on: saved !== null, months: saved };
  const option = on ? installmentOptions.find((each) => each.months === months) : undefined;
  const refunded = refundable === '0.00';
  const cancelled = draft ? 0 : (installmentProgress?.cancelled ?? 0);
  const title =
    cancelled > 0
      ? cancelled === 1
        ? 'Se canceló 1 mensualidad'
        : `Se cancelaron ${cancelled} mensualidades`
      : option && `${pesos(option.amount)} por corte`;
  const lines = !option
    ? []
    : cancelled > 0
      ? ['La compra se devolvió completa.']
      : [
          spreadOver(option),
          between(option),
          ...(!draft && installmentProgress ? [progressOf(installmentProgress, option.months)] : []),
          ...(draft && refunded
            ? ['Como la compra se devolvió completa, solo cuentan las mensualidades anteriores a la devolución.']
            : []),
        ];
  const single = `Los ${pesos(transaction.amount)} contarán completos en el corte del ${dateRange(period.start, period.cutoff)}.${refunded ? ' Como ya se devolvió completa, no podrás volver a ponerla a meses.' : ''}`;
  const preview = option && [`${title}.`, ...lines].join(' ');
  // The choice changes a text that VoiceOver is not reading.
  useAnnouncement(!draft ? null : on ? (preview ?? null) : single);

  return (
    <Card>
      {/* The switch alone is lower than a finger needs, so the whole row changes it. */}
      <Pressable
        accessibilityHint="Reparte el monto entre tus cortes. Se guarda con el botón de abajo."
        accessibilityLabel="Fue a meses sin intereses"
        accessibilityRole="switch"
        accessibilityState={{ checked: on, disabled }}
        disabled={disabled}
        onPress={() => onChange({ on: !on, months: on ? null : saved })}
        style={styles.header}
      >
        <View style={styles.texts}>
          <Text style={styles.title}>Fue a meses sin intereses</Text>
          <Text style={styles.muted}>Reparte el monto entre tus cortes</Text>
        </View>
        <Switch
          accessibilityElementsHidden
          disabled={disabled}
          ios_backgroundColor={colors.inputBorder}
          importantForAccessibility="no-hide-descendants"
          pointerEvents="none"
          trackColor={{ true: colors.primary, false: colors.inputBorder }}
          value={on}
        />
      </Pressable>
      {(on || draft) && (
        <View style={styles.body}>
          {on && (
            <Choice
              disabled={disabled}
              grid
              label="Plazo en meses"
              onChange={(next) => onChange({ on: true, months: Number(next) as InstallmentMonths })}
              options={installmentOptions.map((each) => ({
                value: String(each.months),
                label: String(each.months),
                spoken: `${each.months} meses`,
              }))}
              spokenLabel="Plazo"
              value={months === null ? null : String(months)}
            />
          )}
          {on && !option && <Text style={styles.muted}>Elige un plazo para ver cuánto contará en cada corte.</Text>}
          {option && (
            <View accessibilityLabel={`${draft ? 'Vista previa. ' : ''}${preview}`} accessible style={styles.preview}>
              {draft && <Text style={styles.muted}>Vista previa</Text>}
              <Text style={styles.amount}>{title}</Text>
              {lines.map((line) => (
                <Text key={line} style={styles.muted}>
                  {line}
                </Text>
              ))}
            </View>
          )}
          {!on && <Text style={styles.muted}>{single}</Text>}
          {draft && (
            <>
              <Button
                compact
                disabled={disabled || (on && !option)}
                label={saving ? 'Guardando…' : on ? 'Guardar meses' : 'Volver a pago único'}
                onPress={() => onSave(option?.months ?? null)}
              />
              <Button compact disabled={disabled} kind="secondary" label="Cancelar" onPress={onCancel} />
            </>
          )}
        </View>
      )}
    </Card>
  );
}

const styles = StyleSheet.create({
  header: {
    alignItems: 'center',
    flexDirection: 'row',
    gap: spacing.compact,
    minHeight: minTouchTarget,
    paddingVertical: spacing.compact,
  },
  texts: { flex: 1, gap: spacing.tiny },
  title: { ...typography.heading, color: colors.text },
  muted: { ...typography.description, color: colors.textMuted },
  body: { gap: spacing.compact, paddingBottom: spacing.compact },
  preview: {
    backgroundColor: colors.background,
    borderRadius: radius.button,
    gap: spacing.tiny,
    padding: spacing.medium,
  },
  amount: { ...typography.subtitle, color: colors.text, fontVariant: ['tabular-nums'] },
});
