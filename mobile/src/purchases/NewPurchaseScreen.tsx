import CircleAlert from 'lucide-react-native/icons/circle-alert';
import CreditCard from 'lucide-react-native/icons/credit-card';
import Receipt from 'lucide-react-native/icons/receipt';
import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import type { CreditAccountList, Transaction } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { options } from '../cards/labels';
import { useAccounts } from '../cards/useAccounts';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { Choice } from '../ui/Choice';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { DatePicker } from '../ui/DatePicker';
import { addDays, calendarDate } from '../ui/dates';
import { ExpandableChoice } from '../ui/ExpandableChoice';
import { FormScreen } from '../ui/FormScreen';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { TextField } from '../ui/TextField';
import { useAnnouncement } from '../ui/useAnnouncement';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { CATEGORIES } from './categories';
import { MAX_MERCHANT, accountOf, paymentOptions, usualPayment } from './purchaseForm';
import { useNewPurchase } from './useNewPurchase';

interface Props {
  session: Session;
  onSaved: (purchase: Transaction, earlierPeriod: boolean) => void;
  onBack: () => void;
  onHome: () => void;
  onAddAccount: () => void;
  onCards: () => void;
}

export function NewPurchaseScreen({ session, onSaved, onBack, onHome, onAddAccount, onCards }: Props) {
  const { data, failure, retry, reload } = useAccounts(session);
  const purchase = useNewPurchase(session, {
    onSaved: (saved) => {
      const account = data?.accounts.find(({ id }) => id === saved.accountId);
      onSaved(saved, account !== undefined && saved.periodNumber < account.currentPeriod.number);
    },
    onOutdated: () => void reload(),
  });
  const { recorded } = purchase;

  if (recorded !== undefined) {
    return (
      <Screen>
        <DemoBanner />
        <StatusView
          detail={
            recorded
              ? `Un intento anterior sí llegó: ${pesos(recorded.amount)} en ${recorded.merchant}. Lo que cambiaste después no se guardó.`
              : 'Un intento anterior sí llegó, con los datos que tenía en ese momento. Lo que cambiaste después no se guardó.'
          }
          icon={Receipt}
          title="Esta compra ya se había guardado"
        >
          <Button label="Ver mi corte" onPress={onHome} />
        </StatusView>
      </Screen>
    );
  }
  if (data?.accounts.some(({ archived }) => !archived)) {
    return <Form data={data} onBack={onBack} purchase={purchase} />;
  }
  return (
    <Screen>
      <DemoBanner />
      {data ? (
        <NoAccounts archived={data.accounts.length > 0} onAdd={onAddAccount} onCards={onCards}>
          <Button kind="secondary" label="Regresar" onPress={onBack} />
        </NoAccounts>
      ) : failure ? (
        <StatusView tone="danger" {...CONNECTION_MESSAGES[failure]}>
          <Button label="Reintentar" onPress={retry} />
          <Button kind="secondary" label="Regresar" onPress={onBack} />
        </StatusView>
      ) : (
        <ConnectingView>
          <Button kind="secondary" label="Cancelar" onPress={onBack} />
        </ConnectingView>
      )}
    </Screen>
  );
}

interface FormProps {
  data: CreditAccountList;
  purchase: ReturnType<typeof useNewPurchase>;
  onBack: () => void;
}

const OTHER = 'other';

const NO_CATEGORY = 'Sin categoría';

function Form({ data, purchase, onBack }: FormProps) {
  const { form, change, errors, message, saving, uncertain, save } = purchase;
  const demo = useDemo();
  const slow = useSlow(saving);
  const [calendar, setCalendar] = useState(false);
  const { today, accounts } = data;
  const payments = paymentOptions(accounts);
  // The chosen one may be gone after loading the accounts again. Then the person chooses, not the app.
  const payment =
    form.payment === null ? usualPayment(data) : (payments.find(({ value }) => value === form.payment)?.value ?? null);
  const account = accounts.find(({ id }) => payment !== null && id === accountOf(payment));
  const first = account?.startsOn ?? today;
  const yesterday = addDays(today, -1);
  const date = form.date ?? today;
  const days = [
    { value: today, label: 'Hoy' },
    ...(yesterday >= first ? [{ value: yesterday, label: 'Ayer' }] : []),
    ...(yesterday > first ? [{ value: OTHER, label: 'Otra fecha' }] : []),
  ];
  // Another account may have started later.
  const valid = !account || (date >= first && date <= today);
  const problem = valid ? null : `Esta cuenta empieza el ${calendarDate(first)}. Elige otra fecha.`;
  useAnnouncement(problem);
  const usual = days.find(({ value }) => value === date);
  const another = account !== undefined && valid && (!usual || (calendar && days.length > 2));
  const leave = () =>
    uncertain
      ? confirm(
          'No sabemos si se guardó',
          'Si sales, revisa tu gasto antes de registrarla otra vez: podría duplicarse.',
          'Salir',
          onBack,
        )
      : onBack();

  return (
    <FormScreen busy={saving} message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} onBack={leave}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Nueva compra
        </Text>
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      <Card>
        <View style={styles.fields}>
          <TextField
            editable={!saving}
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
            editable={!saving}
            error={errors.merchant}
            label="Comercio"
            maxLength={MAX_MERCHANT}
            onChangeText={(merchant) => change({ merchant })}
            value={form.merchant}
          />
          <ExpandableChoice
            disabled={saving}
            label="Tarjeta"
            onChange={(next) => change({ payment: next })}
            options={payments}
            placeholder="Elige una tarjeta"
            value={payment}
          />
          <Choice
            disabled={saving}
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
          {valid && <Text style={styles.lead}>Fecha de la compra: {calendarDate(date)}</Text>}
          {another && (
            <DatePicker
              disabled={saving}
              first={first}
              label="Fecha de la compra"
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
          <ExpandableChoice
            disabled={saving}
            label="Categoría (opcional)"
            onChange={(category) => change({ category })}
            options={[{ value: 'NONE' as const, label: NO_CATEGORY }, ...options(CATEGORIES)]}
            placeholder={NO_CATEGORY}
            value={form.category}
          />
        </View>
      </Card>
      <Button
        disabled={saving || payment === null || !valid}
        icon={<CreditCard color={colors.onPrimary} size={18} strokeWidth={2} />}
        label={saving ? 'Guardando…' : 'Guardar compra'}
        onPress={() => payment && void save(payment, date)}
      />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
  problem: { alignItems: 'center', flexDirection: 'row', gap: spacing.tiny },
  problemText: { ...typography.description, color: colors.danger, flex: 1 },
  fields: { gap: spacing.medium, paddingVertical: spacing.compact },
});
