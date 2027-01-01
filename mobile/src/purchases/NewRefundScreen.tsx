import Undo2 from 'lucide-react-native/icons/undo-2';
import { StyleSheet, Text, View } from 'react-native';

import type { CreditAccountList, Transaction, TransactionDetail } from '../api/generated';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { confirm } from '../ui/confirm';
import { FormScreen } from '../ui/FormScreen';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { AlreadyRecorded } from './NewPurchaseScreen';
import { PurchaseFields } from './PurchaseFields';
import { NotReady, leftToRefund } from './PurchaseScreen';
import { formOf, refundChoices } from './purchaseForm';
import { CANCELLED_PURCHASE, useNewPurchase } from './useNewPurchase';
import { usePurchase } from './usePurchase';

interface Props {
  session: Session;
  purchaseId: string;
  onSaved: (refund: Transaction) => void;
  onBack: () => void;
  onHome: () => void;
}

/** A refund of a purchase, which decides its account and its category. */
export function NewRefundScreen({ session, purchaseId, onSaved, onBack, onHome }: Props) {
  const purchase = usePurchase(session, purchaseId, onBack);
  const { state, reload } = purchase;
  return state.name === 'ready' ? (
    <Form
      data={state.accounts}
      detail={state.detail}
      onBack={onBack}
      onHome={onHome}
      onOutdated={() => void reload()}
      onSaved={onSaved}
      session={session}
    />
  ) : (
    <NotReady onBack={onBack} purchase={purchase} />
  );
}

interface FormProps extends Omit<Props, 'purchaseId'> {
  data: CreditAccountList;
  detail: TransactionDetail;
  onOutdated: () => void;
}

function Form({ session, data, detail, onSaved, onOutdated, onBack, onHome }: FormProps) {
  const { transaction, refundable = '0.00' } = detail;
  const { form, change, errors, message, saving, recorded, uncertain, save } = useNewPurchase(
    session,
    { onSaved, onOutdated },
    {
      form: { ...formOf(transaction), amount: '', date: null, category: 'NONE' },
      kind: { type: 'REFUND', purchaseId: transaction.id },
    },
  );
  const demo = useDemo();
  const slow = useSlow(saving);
  const choices = refundChoices(data, form, transaction.accountId, transaction);
  const { payment, date, valid } = choices;
  // An attempt without an answer may be what left nothing, and only a retry finds it.
  const nothingLeft = refundable === '0.00' && !uncertain;
  if (recorded !== undefined) {
    return <AlreadyRecorded onHome={onHome} recorded={recorded} />;
  }
  const leave = () =>
    uncertain
      ? confirm(
          'No sabemos si se guardó',
          'Si sales, revisa las devoluciones de la compra antes de registrarla otra vez: podría duplicarse.',
          'Salir',
          onBack,
        )
      : onBack();

  return (
    <FormScreen busy={saving} message={message ?? (slow ? { text: SLOW_MESSAGE } : null)} onBack={leave}>
      <View style={styles.heading}>
        <Text accessibilityRole="header" style={styles.title}>
          Nueva devolución
        </Text>
        <Text style={styles.lead}>
          {transaction.status === 'CANCELLED' ? CANCELLED_PURCHASE : leftToRefund(refundable)}
        </Text>
        {demo && <Text style={styles.lead}>Es una cuenta de prueba: usa datos inventados.</Text>}
      </View>
      <PurchaseFields
        change={change}
        choices={choices}
        disabled={saving}
        errors={errors}
        form={form}
        linked
        type="REFUND"
      />
      <Button
        disabled={saving || payment === null || !valid || nothingLeft}
        icon={<Undo2 color={colors.onPrimary} size={18} strokeWidth={2} />}
        label={saving ? 'Guardando…' : 'Guardar devolución'}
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
