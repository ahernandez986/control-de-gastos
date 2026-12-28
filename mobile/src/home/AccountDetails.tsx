import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import type { AccountSummary, CreditAccount, InstallmentTotals, LimitUse, PendingPayment, Transaction } from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import { NO_CATEGORY } from '../purchases/PurchaseFields';
import { TransactionRow } from '../purchases/TransactionRow';
import { CATEGORIES } from '../purchases/categories';
import { colors, minTouchTarget, spacing, typography } from '../theme/tokens';
import { Alert } from '../ui/Alert';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { calendarDate, dayHeading } from '../ui/dates';
import { isNegative, pesos, spokenPesos } from '../ui/money';
import { Progress } from '../ui/Progress';
import { announce } from '../ui/useAnnouncement';
import { useLargeText } from '../ui/useLargeText';

/** When the cutoff and the payment start to need attention. */
const NOTICE_DAYS = 3;

/** The rest wait, because they would push everything else down. */
const FIRST_NEAR = 3;

/** "en 3 días", "mañana" or "hoy". */
export const inDays = (days: number): string => (days === 0 ? 'hoy' : days === 1 ? 'mañana' : `en ${days} días`);

const TONES = { UNDER: 'normal', NEAR: 'warning', REACHED: 'warning', EXCEEDED: 'danger' } as const;

/** Inside the card of the spending. */
export function LimitProgress({ limit: { amount, percent, state } }: { limit: LimitUse }) {
  const largeText = useLargeText();
  return (
    <View accessibilityLabel={`${percent}% de tu límite de ${pesos(amount)}`} accessible style={styles.limit}>
      <Progress percent={percent} tone={TONES[state]} />
      <View style={[styles.line, largeText && styles.stacked]}>
        <Text style={styles.detail}>{percent}% de tu límite</Text>
        <Text style={styles.detail}>Límite {pesos(amount)}</Text>
      </View>
    </View>
  );
}

function limitAlert({ amount, difference, state }: LimitUse): string | null {
  switch (state) {
    case 'NEAR':
      return `Cerca de tu límite: te quedan ${pesos(difference)}.`;
    case 'REACHED':
      return `Llegaste a tu límite de ${pesos(amount)}.`;
    case 'EXCEEDED':
      return `Superaste tu límite por ${pesos(difference)}.`;
    default:
      return null;
  }
}

interface Props {
  account: CreditAccount;
  summary: AccountSummary;
  /** Whether the person hid the reminder of the payment of that period. */
  isHidden: (period: number) => boolean;
  onHide: (period: number) => void;
  onTransaction: (id: string) => void;
  onAll: () => void;
}

/** What is below the spending of the period: alerts, payments, where it went and the last transactions. */
export function AccountDetails({ account, summary, isHidden, onHide, onTransaction, onAll }: Props) {
  const { limit, daysToCutoff, period, nearCutoff, pendingPayments, installments, latest, today } = summary;
  const [allNear, setAllNear] = useState(false);
  const aboutLimit = limit && limitAlert(limit);
  const rows = (transactions: Transaction[]) =>
    transactions.map((transaction, index) => (
      <TransactionRow
        account={account}
        day={dayHeading(transaction.date, today)}
        divided={index > 0}
        key={transaction.id}
        onPress={() => onTransaction(transaction.id)}
        transaction={transaction}
      />
    ));
  return (
    <>
      {aboutLimit && <Alert text={aboutLimit} tone={limit?.state === 'EXCEEDED' ? 'danger' : 'warning'} />}
      {daysToCutoff <= NOTICE_DAYS && (
        <Alert text={`Tu corte${period.confirmed ? '' : ' estimado'} es ${inDays(daysToCutoff)}.`} />
      )}
      {pendingPayments.map((payment) => (
        <Payment
          hidden={isHidden(payment.period.number)}
          key={payment.period.number}
          onHide={() => onHide(payment.period.number)}
          payment={payment}
          previous={payment.period.number === period.number - 1}
        />
      ))}
      {nearCutoff.count > 0 && (
        <Card
          title={
            nearCutoff.count === 1
              ? '1 movimiento podría pasar al siguiente corte'
              : `${nearCutoff.count} movimientos podrían pasar al siguiente corte`
          }
        >
          <Text style={[styles.detail, styles.explanation]}>
            {nearCutoff.count === 1
              ? 'El banco puede cargarlo días después.'
              : 'El banco puede cargarlos días después.'}
          </Text>
          {rows(allNear ? nearCutoff.transactions : nearCutoff.transactions.slice(0, FIRST_NEAR))}
          {!allNear && nearCutoff.transactions.length > FIRST_NEAR && (
            <View style={styles.more}>
              <Button
                compact
                kind="secondary"
                label="Ver más"
                onPress={() => setAllNear(true)}
                spokenLabel="Ver más movimientos que podrían pasar al siguiente corte"
              />
            </View>
          )}
          {allNear && nearCutoff.count > nearCutoff.transactions.length && (
            <Text style={[styles.detail, styles.explanation]}>
              Aquí están los {nearCutoff.transactions.length} más recientes.
            </Text>
          )}
        </Card>
      )}
      {installments && <Installments totals={installments} />}
      <Breakdown account={account} summary={summary} />
      {latest.length > 0 && (
        <Card>
          <View style={styles.heading}>
            <Text accessibilityRole="header" style={styles.title}>
              Últimos movimientos
            </Text>
            <Pressable
              accessibilityLabel="Ver todos los movimientos"
              accessibilityRole="button"
              onPress={onAll}
              style={({ pressed }) => [styles.link, pressed && styles.pressed]}
            >
              <Text style={styles.linkText}>Ver todos</Text>
            </Pressable>
          </View>
          {rows(latest)}
        </Card>
      )}
    </>
  );
}

interface PaymentProps {
  payment: PendingPayment;
  /** Whether it is the period right before the open one. */
  previous: boolean;
  hidden: boolean;
  onHide: () => void;
}

function Payment({ payment: { period, spent, daysToPayment }, previous, hidden, onHide }: PaymentProps) {
  const name = previous ? 'corte anterior' : `corte del ${calendarDate(period.cutoff)}`;
  const inFavor = isNegative(spent);
  // Without spending there may be nothing to pay.
  const urgent = daysToPayment <= NOTICE_DAYS && !inFavor && /[1-9]/.test(spent);
  return (
    <Card title={`Pago del ${name}`}>
      <View accessible style={styles.payment}>
        <Text style={styles.amount}>
          {inFavor ? `Saldo a favor: ${pesos(spent.slice(1))}` : `${pesos(spent)} registrados`}
        </Text>
        <Text style={styles.detail}>Fecha límite estimada: {calendarDate(period.paymentDue)}</Text>
        {period.partial && (
          <Text style={styles.detail}>Corte parcial: cuenta desde el {calendarDate(period.start)}.</Text>
        )}
      </View>
      {urgent && !hidden && (
        <View style={styles.reminder}>
          <Alert text={`Tu pago vence ${inDays(daysToPayment)}. Si ya pagaste, ignora este aviso.`}>
            <Button
              compact
              kind="secondary"
              label="Ocultar"
              onPress={() => {
                onHide();
                announce('Aviso de pago oculto.');
              }}
              spokenLabel={`Ocultar el aviso de pago del ${name}`}
            />
          </Alert>
        </View>
      )}
    </Card>
  );
}

/** VoiceOver reads the whole card at once, without the abbreviation. */
function Installments({ totals: { spent, pending, active } }: { totals: InstallmentTotals }) {
  const largeText = useLargeText();
  const purchases = active === 1 ? '1 compra a meses activa' : `${active} compras a meses activas`;
  // Without anything pending, this period has the last installment.
  const explanation = /[1-9]/.test(pending) ? `${purchases}. Lo pendiente se cobra después de este corte.` : purchases;
  return (
    <Card>
      <View
        accessibilityLabel={`Meses sin intereses en este corte, ${pesos(spent)}. Pendiente, ${pesos(pending)}. ${explanation}`}
        accessible
        style={styles.installments}
      >
        <View style={[styles.totals, largeText && styles.stacked]}>
          <View style={largeText ? undefined : styles.half}>
            <Text style={styles.detail}>MSI en este corte</Text>
            <Text style={styles.amount}>{pesos(spent)}</Text>
          </View>
          <View style={largeText ? undefined : styles.half}>
            <Text style={styles.detail}>MSI pendiente</Text>
            <Text style={styles.amount}>{pesos(pending)}</Text>
          </View>
        </View>
        <Text style={styles.detail}>{explanation}</Text>
      </View>
    </Card>
  );
}

function Breakdown({ account, summary: { byCard, topCategories } }: { account: CreditAccount; summary: AccountSummary }) {
  if (byCard.length === 0) {
    return null;
  }
  return (
    <Card title="Por tarjeta">
      {byCard.map(({ cardId, spent }) => {
        const card = account.cards.find(({ id }) => id === cardId);
        return (
          <Amount
            key={cardId ?? 'none'}
            name={card ? cardName(card) : 'Sin tarjeta'}
            spent={spent}
            spoken={card && spokenCard(card)}
          />
        );
      })}
      {topCategories.length > 0 && (
        <Text accessibilityRole="header" style={[styles.title, styles.second]}>
          Principales categorías
        </Text>
      )}
      {topCategories.map(({ category, spent, percent }) => (
        <Amount key={category ?? 'none'} name={category ? CATEGORIES[category] : NO_CATEGORY} percent={percent} spent={spent} />
      ))}
    </Card>
  );
}

interface AmountProps {
  name: string;
  spoken?: string;
  spent: string;
  /** Without it there is no bar. */
  percent?: number;
}

function Amount({ name, spoken = name, spent, percent }: AmountProps) {
  const largeText = useLargeText();
  return (
    <View accessibilityLabel={`${spoken}, ${spokenPesos(spent)}`} accessible style={styles.part}>
      <View style={[styles.line, largeText && styles.stacked]}>
        <Text style={styles.name}>{name}</Text>
        <Text style={styles.spent}>{pesos(spent)}</Text>
      </View>
      {percent !== undefined && <Progress percent={percent} />}
    </View>
  );
}

const styles = StyleSheet.create({
  limit: { gap: spacing.small, paddingBottom: spacing.compact },
  line: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.small, justifyContent: 'space-between' },
  stacked: { alignItems: 'flex-start', flexDirection: 'column', flexWrap: 'nowrap' },
  detail: { ...typography.small, color: colors.textMuted },
  explanation: { paddingVertical: spacing.small },
  heading: {
    alignItems: 'center',
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.small,
    justifyContent: 'space-between',
  },
  title: { ...typography.heading, color: colors.text },
  second: { paddingTop: spacing.medium },
  link: { justifyContent: 'center', minHeight: minTouchTarget, minWidth: minTouchTarget },
  linkText: { ...typography.label, color: colors.primary },
  pressed: { opacity: 0.5 },
  payment: { gap: spacing.tiny, paddingVertical: spacing.small },
  amount: { ...typography.subtitle, color: colors.text, fontVariant: ['tabular-nums'] },
  reminder: { paddingBottom: spacing.compact, paddingTop: spacing.tiny },
  more: { paddingBottom: spacing.compact, paddingTop: spacing.tiny },
  installments: { gap: spacing.small, paddingVertical: spacing.compact },
  totals: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.compact },
  // A long amount goes below the other one instead of being cut.
  half: { flexBasis: 130, flexGrow: 1 },
  part: { gap: spacing.small, paddingVertical: spacing.small },
  name: { ...typography.body, color: colors.text, flexShrink: 1 },
  spent: { ...typography.bodyStrong, color: colors.text, fontVariant: ['tabular-nums'] },
});
