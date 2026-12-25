import Receipt from 'lucide-react-native/icons/receipt';
import { StyleSheet, Text, View } from 'react-native';

import type { CreditAccount, CreditAccountList, TransactionChange, TransactionDetail } from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { DangerTextButton } from '../ui/DangerTextButton';
import { calendarDate, dateAndTime, dateRange } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { NO_CATEGORY, PurchaseFields } from './PurchaseFields';
import { CATEGORIES } from './categories';
import { formOf, purchaseChoices, type PurchaseForm } from './purchaseForm';
import { usePurchase } from './usePurchase';

interface Props {
  session: Session;
  id: string;
  onBack: () => void;
  onDeleted: () => void;
}

export function PurchaseScreen({ session, id, onBack, onDeleted }: Props) {
  const purchase = usePurchase(session, id, onDeleted);
  const { state, form, message, working, edit, remove, retry } = purchase;
  const slow = useSlow(working !== null);
  const shown = message ?? (slow ? { text: SLOW_MESSAGE } : null);

  if (state.name === 'ready') {
    const { detail, accounts } = state;
    return form ? (
      <Editor accounts={accounts} detail={detail} form={form} message={shown} purchase={purchase} />
    ) : (
      <FormScreen busy={working !== null} message={shown} onBack={onBack}>
        <Summary accounts={accounts.accounts} detail={detail} />
        <History accounts={accounts.accounts} changes={detail.changes} />
        <Button disabled={working !== null} label="Editar compra" onPress={edit} />
        <DangerTextButton
          disabled={working !== null}
          label={working === 'deleting' ? 'Borrando…' : 'Borrar compra'}
          onPress={() =>
            confirm(
              '¿Borrar esta compra?',
              'También se borra su historial. No se puede deshacer.',
              'Borrar',
              () => void remove(),
              true,
            )
          }
        />
      </FormScreen>
    );
  }
  return (
    <Screen>
      <DemoBanner />
      {state.name === 'gone' ? (
        <StatusView detail="Se borró en otro dispositivo." icon={Receipt} title="Esta compra ya no existe">
          <Button label="Regresar" onPress={onBack} />
        </StatusView>
      ) : state.name === 'failed' ? (
        <StatusView tone="danger" {...CONNECTION_MESSAGES[state.reason]}>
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

const cardOf = (accounts: CreditAccount[], id: string | undefined) =>
  accounts.flatMap(({ cards }) => cards).find((card) => card.id === id);

function Summary({ detail: { transaction, period }, accounts }: { detail: TransactionDetail; accounts: CreditAccount[] }) {
  const { merchant, amount, date, accountId, cardId, category } = transaction;
  const account = accounts.find(({ id }) => id === accountId);
  const card = cardOf(accounts, cardId);
  return (
    <>
      <View style={styles.heading}>
        <Text accessibilityElementsHidden importantForAccessibility="no" style={styles.merchant}>
          {merchant}
        </Text>
        <Text accessibilityLabel={`${merchant}, ${pesos(amount)}`} accessibilityRole="header" adjustsFontSizeToFit numberOfLines={1} style={styles.amount}>
          {pesos(amount)}
        </Text>
      </View>
      <Card>
        <Field label="Fecha" value={calendarDate(date)} />
        <Field divided label="Cuenta" value={account ? `${account.alias}${account.archived ? ' (archivada)' : ''}` : 'Cuenta no disponible'} />
        <Field
          divided
          label="Tarjeta"
          spoken={card && spokenCard(card)}
          value={card ? cardName(card) : 'Sin tarjeta'}
        />
        <Field divided label="Categoría" value={category ? CATEGORIES[category] : NO_CATEGORY} />
        <Field
          divided
          label={period.confirmed ? 'Corte' : 'Corte estimado'}
          value={dateRange(period.start, period.cutoff)}
        />
      </Card>
    </>
  );
}

interface FieldProps {
  label: string;
  value: string;
  /** For VoiceOver, when the value has signs. */
  spoken?: string;
  divided?: boolean;
}

function Field({ label, value, spoken = value, divided = false }: FieldProps) {
  const largeText = useLargeText();
  return (
    <View
      accessibilityLabel={`${label}: ${spoken}`}
      accessible
      style={[styles.field, largeText && styles.stacked, divided && cardDivider]}
    >
      <Text style={styles.label}>{label}</Text>
      <Text style={[styles.value, !largeText && styles.right]}>{value}</Text>
    </View>
  );
}

const FIELDS: Record<TransactionChange['field'], string> = {
  ACCOUNT: 'Cuenta',
  CARD: 'Tarjeta',
  AMOUNT: 'Monto',
  MERCHANT: 'Comercio',
  DATE: 'Fecha',
  CATEGORY: 'Categoría',
};

function History({ changes, accounts }: { changes: TransactionChange[]; accounts: CreditAccount[] }) {
  return (
    <Card title="Historial">
      {changes.length === 0 && <Text style={[styles.label, styles.empty]}>Esta compra no ha cambiado.</Text>}
      {changes.map(({ field, oldValue, newValue, changedAt }, index) => {
        const from = historyValue(accounts, field, oldValue);
        const to = historyValue(accounts, field, newValue);
        return (
          <View
            accessibilityLabel={`${FIELDS[field]}: antes ${from.spoken}, después ${to.spoken}. ${dateAndTime(changedAt)}`}
            accessible
            key={`${changedAt} ${field}`}
            style={[styles.change, index > 0 && cardDivider]}
          >
            <Text style={styles.value}>{FIELDS[field]}</Text>
            <Text style={styles.label}>Antes: {from.text}</Text>
            <Text style={styles.label}>Después: {to.text}</Text>
            <Text style={styles.moment}>{dateAndTime(changedAt)}</Text>
          </View>
        );
      })}
    </Card>
  );
}

/** The history keeps the identifiers of accounts and cards, which may have been deleted later. */
function historyValue(accounts: CreditAccount[], field: TransactionChange['field'], value: string | undefined) {
  const same = (text: string) => ({ text, spoken: text });
  switch (field) {
    case 'ACCOUNT':
      return same(accounts.find(({ id }) => id === value)?.alias ?? 'Cuenta eliminada');
    case 'CARD': {
      const card = cardOf(accounts, value);
      return card
        ? { text: cardName(card), spoken: spokenCard(card) }
        : same(value === undefined ? 'Sin tarjeta' : 'Tarjeta eliminada');
    }
    case 'AMOUNT':
      return same(pesos(value ?? ''));
    case 'DATE':
      return same(calendarDate(value ?? ''));
    case 'CATEGORY':
      return same(value === undefined ? NO_CATEGORY : CATEGORIES[value as keyof typeof CATEGORIES]);
    case 'MERCHANT':
      return same(value ?? '');
  }
}

interface EditorProps {
  detail: TransactionDetail;
  accounts: CreditAccountList;
  form: PurchaseForm;
  message: Parameters<typeof FormScreen>[0]['message'];
  purchase: ReturnType<typeof usePurchase>;
}

function Editor({ detail: { transaction }, accounts, form, message, purchase }: EditorProps) {
  const { errors, change, stopEditing, save, working, uncertain } = purchase;
  const saving = working !== null;
  // It can stay in its account, even if it is archived.
  const own = accounts.accounts.map((account) =>
    account.id === transaction.accountId ? { ...account, archived: false } : account,
  );
  const choices = purchaseChoices({ ...accounts, accounts: own }, form, null);
  const { payment, date, valid } = choices;
  const original = formOf(transaction);
  const changed = (Object.keys(original) as (keyof PurchaseForm)[]).some((key) => original[key] !== form[key]);
  const leave = () =>
    uncertain
      ? confirm(
          'No sabemos si se guardó',
          'Si sales, cargaremos los datos que tiene el servidor.',
          'Salir',
          stopEditing,
        )
      : changed
      ? confirm('¿Descartar tus cambios?', 'Lo que escribiste no se guardará.', 'Descartar', stopEditing)
      : stopEditing();

  return (
    <FormScreen busy={saving} message={message} onBack={leave}>
      <Text accessibilityRole="header" style={styles.title}>
        Editar compra
      </Text>
      <PurchaseFields change={change} choices={choices} disabled={saving} errors={errors} form={form} />
      <Button
        disabled={saving || payment === null || !valid}
        label={saving ? 'Guardando…' : 'Guardar cambios'}
        onPress={() => payment && void save(payment, date)}
      />
    </FormScreen>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text },
  heading: { alignItems: 'center', gap: spacing.tiny },
  merchant: { ...typography.lead, color: colors.textMuted, textAlign: 'center' },
  amount: { ...typography.amount, color: colors.text, fontVariant: ['tabular-nums'] },
  field: {
    flexDirection: 'row',
    gap: spacing.compact,
    justifyContent: 'space-between',
    paddingVertical: spacing.compact,
  },
  stacked: { flexDirection: 'column', gap: spacing.tiny },
  label: { ...typography.description, color: colors.textMuted },
  value: { ...typography.bodyStrong, color: colors.text, flexShrink: 1 },
  right: { textAlign: 'right' },
  empty: { paddingVertical: spacing.compact },
  change: { gap: spacing.tiny, paddingVertical: spacing.compact },
  moment: { ...typography.caption, color: colors.textMuted },
});
