import CreditCard from 'lucide-react-native/icons/credit-card';
import Receipt from 'lucide-react-native/icons/receipt';
import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import type { CreditAccountList, NewTransaction, Transaction } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { useAccounts } from '../cards/useAccounts';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Choice } from '../ui/Choice';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { FormScreen } from '../ui/FormScreen';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { PurchaseFields } from './PurchaseFields';
import { nounOf, purchaseChoices, usualPayment } from './purchaseForm';
import { useNewPurchase } from './useNewPurchase';

const TYPES = [
  { value: 'PURCHASE' as const, label: 'Compra' },
  { value: 'REFUND' as const, label: 'Devolución' },
];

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
    return <AlreadyRecorded onHome={onHome} recorded={recorded} />;
  }
  if (data?.accounts.some(({ archived }) => !archived)) {
    return <MovementForm data={data} onBack={onBack} purchase={purchase} />;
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

interface AlreadyRecordedProps {
  /** Null if it is not certain which attempt arrived. */
  recorded: NewTransaction | null;
  onHome: () => void;
}

export function AlreadyRecorded({ recorded, onHome }: AlreadyRecordedProps) {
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
        title={`${recorded ? `Esta ${nounOf(recorded.type ?? 'PURCHASE')}` : 'Este movimiento'} ya se había guardado`}
      >
        <Button label="Ver mi corte" onPress={onHome} />
      </StatusView>
    </Screen>
  );
}

interface FormProps {
  data: CreditAccountList;
  purchase: ReturnType<typeof useNewPurchase>;
  onBack: () => void;
  /** Before the word "compra" or "devolución". */
  verb?: string;
  /** The card of someone who chose none. By default, the last one used. */
  usual?: string | null;
  /** Leaving without an answer needs no warning, because another screen tells what happened. */
  canLeave?: boolean;
  /** Between the title and the fields. */
  children?: ReactNode;
}

export function MovementForm(props: FormProps) {
  const { data, purchase, onBack, verb = 'Nueva', usual = usualPayment(data), canLeave = false, children } = props;
  const { form, type, change, changeType, errors, message, saving, uncertain, save } = purchase;
  const demo = useDemo();
  const slow = useSlow(saving);
  const choices = purchaseChoices(data, form, usual);
  const { payment, date, valid } = choices;
  const leave = () =>
    uncertain && !canLeave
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
          {verb} {nounOf(type)}
        </Text>
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      {children}
      <Choice
        disabled={saving}
        label="Tipo de movimiento"
        onChange={changeType}
        options={TYPES}
        value={type}
      />
      <PurchaseFields type={type} change={change} choices={choices} disabled={saving} errors={errors} form={form} />
      <Button
        disabled={saving || payment === null || !valid}
        icon={<CreditCard color={colors.onPrimary} size={18} strokeWidth={2} />}
        label={saving ? 'Guardando…' : `Guardar ${nounOf(type)}`}
        onPress={() => payment && void save(payment, date)}
      />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  heading: { gap: spacing.small },
  title: { ...typography.title, color: colors.text },
  lead: { ...typography.description, color: colors.textMuted },
});
