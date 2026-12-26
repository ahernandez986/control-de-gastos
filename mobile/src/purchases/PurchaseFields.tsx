import CircleAlert from 'lucide-react-native/icons/circle-alert';
import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import type { TransactionType } from '../api/generated';
import { options } from '../cards/labels';
import { colors, spacing, typography } from '../theme/tokens';
import { Card } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { DatePicker } from '../ui/DatePicker';
import { addDays, calendarDate } from '../ui/dates';
import { ExpandableChoice } from '../ui/ExpandableChoice';
import { TextField } from '../ui/TextField';
import { useAnnouncement } from '../ui/useAnnouncement';
import { CATEGORIES } from './categories';
import {
  MAX_MERCHANT,
  REFUND_PROBLEMS,
  nounOf,
  type PurchaseChoices,
  type PurchaseErrors,
  type PurchaseForm,
} from './purchaseForm';

const OTHER = 'other';

export const NO_CATEGORY = 'Sin categoría';

interface Props {
  form: PurchaseForm;
  choices: PurchaseChoices;
  errors: PurchaseErrors;
  change: (changes: Partial<PurchaseForm>) => void;
  disabled: boolean;
  /** By default, a purchase. */
  type?: TransactionType;
  /** A refund with its purchase, which has the category. */
  linked?: boolean;
}

/** What a purchase or a refund has, to record it or to edit it. */
export function PurchaseFields({ form, choices, errors, change, disabled, type = 'PURCHASE', linked = false }: Props) {
  const [calendar, setCalendar] = useState(false);
  const { payments, payment, today, first, date, valid } = choices;
  const yesterday = addDays(today, -1);
  const days = [
    { value: today, label: 'Hoy' },
    ...(yesterday >= first ? [{ value: yesterday, label: 'Ayer' }] : []),
    ...(yesterday > first ? [{ value: OTHER, label: 'Otra fecha' }] : []),
  ];
  const problem = valid
    ? null
    : linked
      ? REFUND_PROBLEMS['/problems/refund-before-purchase']!
      : `Esta cuenta empieza el ${calendarDate(first)}. Elige otra fecha.`;
  const dateName = `Fecha de la ${nounOf(type)}`;
  useAnnouncement(problem);
  const usual = days.find(({ value }) => value === date);
  const another = payment !== null && valid && (!usual || (calendar && days.length > 2));

  return (
    <Card>
      <View style={styles.fields}>
        <TextField
          editable={!disabled}
          error={errors.amount}
          keyboardType="decimal-pad"
          label="Monto en pesos"
          maxLength={14}
          onChangeText={(amount) => change({ amount })}
          placeholder="0.00"
          value={form.amount}
        />
        <TextField
          autoCapitalize="words"
          editable={!disabled}
          error={errors.merchant}
          label="Comercio"
          maxLength={MAX_MERCHANT}
          onChangeText={(merchant) => change({ merchant })}
          value={form.merchant}
        />
        <ExpandableChoice
          disabled={disabled}
          label="Tarjeta"
          onChange={(next) => change({ payment: next })}
          options={payments}
          placeholder="Elige una tarjeta"
          value={payment}
        />
        <Choice
          disabled={disabled}
          label="Fecha"
          onChange={(day) => {
            setCalendar(day === OTHER);
            if (day !== OTHER) {
              change({ date: day });
            } else if (!valid) {
              change({ date: first });
            }
          }}
          options={days}
          value={another ? OTHER : (usual?.value ?? null)}
        />
        {/* Also for "Hoy": the form may have been open since yesterday. */}
        {valid && <Text style={styles.lead}>{dateName}: {calendarDate(date)}</Text>}
        {another && (
          <DatePicker
            disabled={disabled}
            first={first}
            label={dateName}
            last={today}
            onChange={(day) => change({ date: day })}
            value={date}
          />
        )}
        {problem && (
          <View accessible style={styles.problem}>
            <CircleAlert color={colors.danger} size={16} strokeWidth={2} />
            <Text style={styles.problemText}>{problem}</Text>
          </View>
        )}
        {!linked && (
          <ExpandableChoice
            disabled={disabled}
            label="Categoría (opcional)"
            onChange={(category) => change({ category })}
            options={[{ value: 'NONE' as const, label: NO_CATEGORY }, ...options(CATEGORIES)]}
            placeholder={NO_CATEGORY}
            value={form.category}
          />
        )}
      </View>
    </Card>
  );
}

const styles = StyleSheet.create({
  lead: { ...typography.description, color: colors.textMuted },
  problem: { alignItems: 'center', flexDirection: 'row', gap: spacing.tiny },
  problemText: { ...typography.description, color: colors.danger, flex: 1 },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
});
