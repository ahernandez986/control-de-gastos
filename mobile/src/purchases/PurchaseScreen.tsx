import ChevronRight from 'lucide-react-native/icons/chevron-right';
import Receipt from 'lucide-react-native/icons/receipt';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import type {
  CreditAccount,
  CreditAccountList,
  TransactionChange,
  TransactionDetail,
  TransactionType,
} from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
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
import { useSeen } from '../ui/useSeen';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { InstallmentsCard, canHavePlan } from './InstallmentsCard';
import { NO_CATEGORY, PurchaseFields } from './PurchaseFields';
import { CATEGORIES } from './categories';
import { formOf, nounOf, purchaseChoices, refundChoices, type PurchaseForm } from './purchaseForm';
import { usePurchase } from './usePurchase';

const NOT_UPDATED = 'No pudimos actualizar estos datos. Quizá no veas los últimos cambios.';

interface Props {
  session: Session;
  id: string;
  onBack: () => void;
  onDeleted: (type: TransactionType) => void;
  /** Opens another one: a refund of this purchase, or the purchase of this refund. */
  onOpen: (id: string) => void;
  onRefund: () => void;
  /** The refund that the person has just recorded. */
  savedRefundId?: string;
}

export function PurchaseScreen({ session, id, onBack, onDeleted, onOpen, onRefund, savedRefundId }: Props) {
  const purchase = usePurchase(session, id, onDeleted);
  const { state, form, message, working, outdated, edit, move, remove, refuseDeletion } = purchase;
  const { planDraft, planUncertain, choosePlan, cancelPlan, spread } = purchase;
  const slow = useSlow(working !== null);
  const seen = useSeen(savedRefundId);
  const savedRefund = savedRefundId !== undefined && !seen;
  const news = [savedRefund && 'Tu devolución se guardó.', outdated && NOT_UPDATED].filter(Boolean).join(' ');
  const shown =
    message ?? (slow ? { text: SLOW_MESSAGE } : !form && news ? { text: news, failed: outdated } : null);

  if (state.name === 'ready') {
    const { detail, accounts } = state;
    const { type, accountId, status } = detail.transaction;
    // It can only be seen or deleted, also if the bank cancelled it while the person was editing it.
    const cancelled = status === 'CANCELLED';
    const noun = nounOf(type);
    const archived = accounts.accounts.some((account) => account.id === accountId && account.archived);
    const refundable = type === 'PURCHASE' && !cancelled && detail.refundable !== '0.00';
    // Without a term there is nothing to lose yet.
    const unsaved = planDraft !== null && (!planDraft.on || planDraft.months !== null);
    const leave = () =>
      planUncertain
        ? confirm(
            'No sabemos si se guardaron los meses',
            'Al volver a abrir esta compra verás los datos que tiene el servidor.',
            'Salir',
            onBack,
          )
        : !unsaved
          ? onBack()
          : confirm('¿Descartar tus cambios?', 'Los meses de esta compra no cambiarán.', 'Descartar', onBack);
    return form && !cancelled ? (
      <Editor accounts={accounts} detail={detail} form={form} message={shown} purchase={purchase} />
    ) : (
      <FormScreen busy={working !== null} message={shown} onBack={leave}>
        <Summary accounts={accounts.accounts} detail={detail} />
        {canHavePlan(detail) && (
          <InstallmentsCard
            detail={detail}
            disabled={working !== null}
            draft={planDraft}
            onCancel={cancelPlan}
            onChange={choosePlan}
            onSave={(months) => void spread(months)}
            saving={working === 'spreading'}
          />
        )}
        <Links detail={detail} disabled={working !== null || planDraft !== null} onOpen={onOpen} />
        {(!cancelled || detail.changes.length > 0) && (
          <History accounts={accounts.accounts} changes={detail.changes} noun={noun} />
        )}
        {/* They would lose the months that are not saved. */}
        {!planDraft && (
          <>
            {!cancelled && <Button disabled={working !== null} label={`Editar ${noun}`} onPress={edit} />}
            {refundable && !archived && (
              <Button disabled={working !== null} kind="secondary" label="Registrar devolución" onPress={onRefund} />
            )}
            {refundable && archived && (
              <Text style={styles.label}>Restaura esta cuenta en Tarjetas para registrar una devolución.</Text>
            )}
            {detail.move === 'NEXT' && (
              <Text style={styles.label}>
                Está en los últimos días del corte. Muévela si tu banco la cobró en el siguiente.
              </Text>
            )}
            {detail.move && (
              <Button
                disabled={working !== null}
                kind="secondary"
                label={
                  working === 'moving'
                    ? 'Moviendo…'
                    : detail.move === 'NEXT'
                      ? 'Pasar al siguiente corte'
                      : 'Regresar al corte de su fecha'
                }
                onPress={() => void move(detail.move === 'NEXT')}
              />
            )}
            <DangerTextButton
              disabled={working !== null}
              label={working === 'deleting' ? 'Borrando…' : `Borrar ${noun}`}
              onPress={() =>
                detail.refunds.length > 0
                  ? refuseDeletion()
                  : confirm(
                      `¿Borrar esta ${noun}?`,
                      'También se borra su historial. No se puede deshacer.',
                      'Borrar',
                      () => void remove(),
                      true,
                    )
              }
            />
          </>
        )}
      </FormScreen>
    );
  }
  return <NotReady onBack={onBack} purchase={purchase} />;
}

interface NotReadyProps {
  purchase: ReturnType<typeof usePurchase>;
  onBack: () => void;
}

/** While it loads, or if it cannot be shown. */
export function NotReady({ purchase: { state, retry }, onBack }: NotReadyProps) {
  return (
    <Screen>
      <DemoBanner />
      {state.name === 'gone' ? (
        <StatusView detail="Se borró, aquí o en otro dispositivo." icon={Receipt} title="Este movimiento ya no existe">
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
  const { type, merchant, date, accountId, cardId, category, status } = transaction;
  const cancelled = status === 'CANCELLED';
  const amount = type === 'REFUND' ? `-${transaction.amount}` : transaction.amount;
  const account = accounts.find(({ id }) => id === accountId);
  const card = cardOf(accounts, cardId);
  return (
    <>
      <View style={styles.heading}>
        <Text accessibilityElementsHidden importantForAccessibility="no" style={styles.merchant}>
          {merchant}
        </Text>
        <Text accessibilityLabel={cancelled ? `${merchant}, compra cancelada de ${pesos(amount)}` : type === 'REFUND' ? `${merchant}, devolución de ${pesos(transaction.amount)}` : `${merchant}, ${pesos(amount)}`} accessibilityRole="header" adjustsFontSizeToFit numberOfLines={1} style={[styles.amount, cancelled && styles.cancelled]}>
          {pesos(amount)}
        </Text>
        {cancelled && <Text style={styles.notice}>Tu banco canceló esta compra. No suma en tu gasto.</Text>}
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
        {transaction.movedByHand && <Field divided label="Cambio de corte" value="Movida a mano" />}
      </Card>
    </>
  );
}

interface LinksProps {
  detail: TransactionDetail;
  disabled: boolean;
  onOpen: (id: string) => void;
}

/** The refunds of a purchase, or the purchase of a refund. */
function Links({ detail: { transaction, purchase, refunds, refundable }, disabled, onOpen }: LinksProps) {
  if (transaction.type === 'REFUND') {
    return purchase ? (
      <Card title="Compra">
        <Link
          amount={pesos(purchase.amount)}
          disabled={disabled}
          name={purchase.merchant}
          onPress={() => onOpen(purchase.id)}
          date={purchase.date}
        />
      </Card>
    ) : (
      <Text style={styles.label}>Esta devolución no está ligada a una compra.</Text>
    );
  }
  return refunds.length === 0 ? null : (
    <Card title="Devoluciones">
      {refunds.map(({ id, merchant, amount, date }, index) => (
        <Link
          amount={pesos(`-${amount}`)}
          date={date}
          disabled={disabled}
          divided={index > 0}
          key={id}
          name={merchant}
          onPress={() => onOpen(id)}
          spokenAmount={`devolución de ${pesos(amount)}`}
        />
      ))}
      <Text style={[styles.label, styles.empty, cardDivider]}>
        {leftToRefund(refundable!)}
      </Text>
    </Card>
  );
}

export const leftToRefund = (refundable: string) =>
  refundable === '0.00' ? 'Ya se devolvió completa.' : `Quedan ${pesos(refundable)} por devolver de esta compra.`;

interface LinkProps {
  name: string;
  date: string;
  amount: string;
  /** For VoiceOver, when the amount has a sign. */
  spokenAmount?: string;
  disabled: boolean;
  divided?: boolean;
  onPress: () => void;
}

function Link({ name, date, amount, spokenAmount = amount, disabled, divided = false, onPress }: LinkProps) {
  const largeText = useLargeText();
  return (
    <Pressable
      accessibilityLabel={`${name}, ${spokenAmount}, ${calendarDate(date)}`}
      accessibilityRole="button"
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [styles.link, divided && cardDivider, pressed && styles.pressed, disabled && styles.disabled]}
    >
      <View style={[styles.linkContent, largeText && styles.stacked]}>
        <View style={!largeText && styles.linkText}>
          <Text style={styles.value}>{name}</Text>
          <Text style={styles.moment}>{calendarDate(date)}</Text>
        </View>
        <Text style={[styles.value, styles.figures]}>{amount}</Text>
      </View>
      <ChevronRight color={colors.textMuted} size={18} strokeWidth={2} />
    </Pressable>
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

interface HistoryProps {
  changes: TransactionChange[];
  accounts: CreditAccount[];
  noun: string;
}

function History({ changes, accounts, noun }: HistoryProps) {
  return (
    <Card title="Historial">
      {changes.length === 0 && <Text style={[styles.label, styles.empty]}>Esta {noun} no ha cambiado.</Text>}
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

function Editor({ detail: { transaction, purchase: original }, accounts, form, message, purchase }: EditorProps) {
  const { errors, change, stopEditing, save, working, uncertain } = purchase;
  const saving = working !== null;
  // It can stay in its account, even if it is archived.
  const own = accounts.accounts.map((account) =>
    account.id === transaction.accountId ? { ...account, archived: false } : account,
  );
  const data = { ...accounts, accounts: own };
  const choices = original
    ? refundChoices(data, form, transaction.accountId, original)
    : purchaseChoices(data, form, null);
  const { payment, date, valid } = choices;
  const before = formOf(transaction);
  const changed = (Object.keys(before) as (keyof PurchaseForm)[]).some((key) => before[key] !== form[key]);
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
        Editar {nounOf(transaction.type)}
      </Text>
      <PurchaseFields
        change={change}
        choices={choices}
        disabled={saving}
        errors={errors}
        form={form}
        linked={original !== undefined}
        type={transaction.type}
      />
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
  cancelled: { color: colors.textMuted, textDecorationLine: 'line-through' },
  notice: { ...typography.description, color: colors.text, textAlign: 'center' },
  field: {
    flexDirection: 'row',
    gap: spacing.compact,
    justifyContent: 'space-between',
    paddingVertical: spacing.compact,
  },
  stacked: { alignItems: 'flex-start', flexDirection: 'column', gap: spacing.tiny },
  label: { ...typography.description, color: colors.textMuted },
  value: { ...typography.bodyStrong, color: colors.text, flexShrink: 1 },
  right: { textAlign: 'right' },
  link: {
    alignItems: 'center',
    borderRadius: radius.badge,
    flexDirection: 'row',
    gap: spacing.small,
    minHeight: minTouchTarget,
    paddingVertical: spacing.compact,
  },
  linkContent: { alignItems: 'center', flex: 1, flexDirection: 'row', flexWrap: 'wrap', gap: spacing.small },
  linkText: { flexBasis: 120, flexGrow: 1, flexShrink: 1 },
  figures: { fontVariant: ['tabular-nums'] },
  pressed: { backgroundColor: colors.neutralSoft },
  disabled: { opacity: 0.5 },
  empty: { paddingVertical: spacing.compact },
  change: { gap: spacing.tiny, paddingVertical: spacing.compact },
  moment: { ...typography.caption, color: colors.textMuted },
});
