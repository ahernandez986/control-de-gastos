import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import type { LucideIcon } from 'lucide-react-native';
import { useMemo, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CategoryFilter, CreditAccount, Transaction, TransactionList } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { BANKS, cardName, options, spokenCard } from '../cards/labels';
import { useAccounts } from '../cards/useAccounts';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, iconBox, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { Banner } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { dateRange, dayHeading } from '../ui/dates';
import { ExpandableChoice } from '../ui/ExpandableChoice';
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { CategoryIcon } from './CategoryIcon';
import { NO_CATEGORY } from './PurchaseFields';
import { CATEGORIES } from './categories';
import { useTransactions, type TransactionQuery } from './useTransactions';

const NOT_UPDATED = 'No pudimos actualizar tus movimientos. Quizá no veas los últimos cambios.';

const ALL = 'ALL';

interface Props {
  session: Session;
  onTransaction: (id: string) => void;
  onAddAccount: () => void;
  onCards: () => void;
}

/** What the person chose. An account of null is the usual one. */
interface Chosen {
  accountId: string | null;
  period: number | null;
  cardId: string | null;
  category: CategoryFilter | null;
}

const NOTHING: Chosen = { accountId: null, period: null, cardId: null, category: null };

export function TransactionsScreen({ session, onTransaction, onAddAccount, onCards }: Props) {
  const { data, failure, retry } = useAccounts(session);
  const [chosen, setChosen] = useState(NOTHING);
  // The archived ones keep their purchases, so they go last.
  const accounts = [...(data?.accounts ?? [])].sort((a, b) => Number(a.archived) - Number(b.archived));
  const account =
    accounts.find(({ id }) => id === chosen.accountId) ??
    accounts.find(({ id, archived }) => !archived && id === data?.lastUsed?.accountId) ??
    accounts[0];

  return (
    <Screen edges={['top', 'left', 'right']}>
      <DemoBanner />
      <Text accessibilityRole="header" style={styles.title}>
        Movimientos
      </Text>
      {account ? (
        <Movements
          account={account}
          accounts={accounts}
          chosen={chosen}
          onChoose={(changes) => setChosen((current) => ({ ...current, ...changes }))}
          onRetryAccounts={failure ? retry : null}
          onTransaction={onTransaction}
          session={session}
        />
      ) : data ? (
        <NoAccounts archived={false} onAdd={onAddAccount} onCards={onCards} />
      ) : failure ? (
        <StatusView tone="danger" {...CONNECTION_MESSAGES[failure]}>
          <Button label="Reintentar" onPress={retry} />
        </StatusView>
      ) : (
        <ConnectingView />
      )}
    </Screen>
  );
}

interface MovementsProps {
  session: Session;
  account: CreditAccount;
  accounts: CreditAccount[];
  chosen: Chosen;
  onChoose: (changes: Partial<Chosen>) => void;
  onRetryAccounts: (() => void) | null;
  onTransaction: (id: string) => void;
}

function Movements({ session, account, accounts, chosen, onChoose, onRetryAccounts, onTransaction }: MovementsProps) {
  const { id: accountId, cards } = account;
  const { period, category } = chosen;
  // Someone may have deleted it from another phone.
  const cardId = cards.some(({ id }) => id === chosen.cardId) ? chosen.cardId : null;
  const query = useMemo<TransactionQuery>(
    () => ({ accountId, period, cardId, category }),
    [accountId, period, cardId, category],
  );
  const { list, failure, loading, retry, more } = useTransactions(session, query);
  const slow = useSlow(loading && !list);
  const filtered = cardId !== null || category !== null;

  return (
    <ScrollView contentContainerStyle={styles.content}>
      {accounts.length > 1 && (
        <ExpandableChoice
          label="Cuenta"
          // Another account has other periods and other cards.
          onChange={(id) => onChoose({ ...NOTHING, accountId: id, category })}
          options={accounts.map(({ id, alias, bank, archived }) => ({
            value: id,
            label: `${alias} · ${BANKS[bank]}${archived ? ' (archivada)' : ''}`,
          }))}
          placeholder=""
          value={accountId}
        />
      )}
      {list && <Period list={list} onChange={(next) => onChoose({ accountId, period: next })} />}
      {cards.length > 0 && (
        <ExpandableChoice
          label="Tarjeta"
          onChange={(id) => onChoose({ accountId, cardId: id === ALL ? null : id })}
          options={[
            { value: ALL, label: 'Todas las tarjetas' },
            ...cards.map((card) => ({
              value: card.id,
              label: `${cardName(card)}${card.active ? '' : ' (desactivada)'}`,
              spoken: `${spokenCard(card)}${card.active ? '' : ', desactivada'}`,
            })),
          ]}
          placeholder=""
          value={cardId ?? ALL}
        />
      )}
      <ExpandableChoice
        label="Categoría"
        onChange={(next) => onChoose({ category: next === ALL ? null : next })}
        options={[
          { value: ALL, label: 'Todas las categorías' },
          ...options(CATEGORIES),
          { value: 'NONE' as const, label: NO_CATEGORY },
        ]}
        placeholder=""
        value={category ?? ALL}
      />
      <Banner message={failure || onRetryAccounts ? { text: NOT_UPDATED, failed: true } : null} />
      {(failure || onRetryAccounts) && (
        <Button
          compact
          kind="secondary"
          label="Reintentar"
          onPress={() => {
            onRetryAccounts?.();
            retry();
          }}
        />
      )}
      {loading && <Text style={styles.note}>{slow ? SLOW_MESSAGE : 'Actualizando tus movimientos…'}</Text>}
      {list && (
        <>
          <Summary filtered={filtered} list={list} />
          {/* Not while it may be out of date. */}
          {list.count === 0 && !loading && !failure && (
            <Text style={styles.note}>
              {filtered ? 'Ninguna compra coincide con los filtros.' : 'No hay compras en este corte.'}
            </Text>
          )}
          {filtered && (
            <Button
              compact
              kind="secondary"
              label="Quitar filtros"
              onPress={() => onChoose({ cardId: null, category: null })}
            />
          )}
          <Days account={account} list={list} onTransaction={onTransaction} />
          {list.nextCursor && (
            <Button disabled={loading} kind="secondary" label="Ver más" onPress={more} />
          )}
        </>
      )}
    </ScrollView>
  );
}

/** Null is the open period, also when it closes and another one opens. */
function Period({ list: { period }, onChange }: { list: TransactionList; onChange: (period: number | null) => void }) {
  const { number, start, cutoff, confirmed, open } = period;
  const range = dateRange(start, cutoff);
  const name = `${open ? 'Corte actual' : 'Corte anterior'}${confirmed ? '' : ', fecha estimada'}`;
  return (
    <View style={styles.period}>
      <Arrow
        disabled={number === 1}
        icon={ChevronLeft}
        label="Corte anterior"
        onPress={() => onChange(number - 1)}
      />
      <View accessible style={styles.dates}>
        <Text style={styles.range}>{range}</Text>
        <Text style={styles.periodName}>{name}</Text>
      </View>
      <Arrow disabled={open} icon={ChevronRight} label="Corte siguiente" onPress={() => onChange(number + 1)} />
    </View>
  );
}

interface ArrowProps {
  icon: LucideIcon;
  label: string;
  disabled: boolean;
  onPress: () => void;
}

function Arrow({ icon: Icon, label, disabled, onPress }: ArrowProps) {
  return (
    <Pressable
      accessibilityLabel={label}
      accessibilityRole="button"
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [styles.arrow, pressed && styles.pressed, disabled && styles.disabled]}
    >
      <Icon color={colors.text} size={20} strokeWidth={2} />
    </Pressable>
  );
}

function Summary({ list: { count, total, spent }, filtered }: { list: TransactionList; filtered: boolean }) {
  const largeText = useLargeText();
  return (
    <View accessible style={[styles.summary, largeText && styles.stacked]}>
      <Text style={styles.count}>{count === 1 ? '1 movimiento' : `${count} movimientos`}</Text>
      <Text style={styles.total}>
        {pesos(total)}
        {filtered && <Text style={styles.count}> de {pesos(spent)}</Text>}
      </Text>
    </View>
  );
}

interface DaysProps {
  account: CreditAccount;
  list: TransactionList;
  onTransaction: (id: string) => void;
}

function Days({ account, list: { today, transactions }, onTransaction }: DaysProps) {
  const days = new Map<string, Transaction[]>();
  for (const transaction of transactions) {
    days.set(transaction.date, [...(days.get(transaction.date) ?? []), transaction]);
  }
  return [...days].map(([date, found]) => (
    <View key={date} style={styles.day}>
      <Text accessibilityRole="header" style={styles.dayName}>
        {dayHeading(date, today)}
      </Text>
      <Card>
        {found.map((transaction, index) => (
          <Row
            account={account}
            divided={index > 0}
            key={transaction.id}
            onPress={() => onTransaction(transaction.id)}
            transaction={transaction}
          />
        ))}
      </Card>
    </View>
  ));
}

interface RowProps {
  transaction: Transaction;
  account: CreditAccount;
  divided: boolean;
  onPress: () => void;
}

function Row({ transaction: { merchant, amount, category, cardId }, account, divided, onPress }: RowProps) {
  const largeText = useLargeText();
  const card = account.cards.find(({ id }) => id === cardId);
  const name = category ? CATEGORIES[category] : NO_CATEGORY;
  return (
    <Pressable
      accessibilityHint="Abre la compra para verla, editarla o borrarla."
      accessibilityLabel={[merchant, pesos(amount), name, ...(card ? [spokenCard(card)] : [])].join(', ')}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.row, divided && cardDivider, pressed && styles.pressed]}
    >
      <CategoryIcon category={category} />
      <View style={[styles.rowContent, largeText && styles.stacked]}>
        <View style={styles.rowText}>
          <Text style={styles.merchant}>{merchant}</Text>
          <Text style={styles.detail}>{card ? `${name} · ${cardName(card)}` : name}</Text>
        </View>
        <Text style={styles.amount}>{pesos(amount)}</Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text, padding: spacing.large, paddingBottom: 0 },
  content: { gap: spacing.medium, padding: spacing.large },
  note: { ...typography.description, color: colors.textMuted },
  period: { alignItems: 'center', flexDirection: 'row', gap: spacing.small },
  dates: { flex: 1 },
  range: { ...typography.bodyStrong, color: colors.text, textAlign: 'center' },
  periodName: { ...typography.small, color: colors.textMuted, textAlign: 'center' },
  arrow: {
    alignItems: 'center',
    backgroundColor: colors.surface,
    borderColor: colors.border,
    borderRadius: iconBox.back / 2,
    borderWidth: 1,
    height: iconBox.back,
    justifyContent: 'center',
    width: iconBox.back,
  },
  pressed: { backgroundColor: colors.neutralSoft },
  disabled: { opacity: 0.5 },
  summary: { alignItems: 'baseline', flexDirection: 'row', gap: spacing.small, justifyContent: 'space-between' },
  stacked: { alignItems: 'flex-start', flexDirection: 'column' },
  count: { ...typography.description, color: colors.textMuted },
  total: { ...typography.heading, color: colors.text, flexShrink: 1, fontVariant: ['tabular-nums'] },
  day: { gap: spacing.small },
  dayName: { ...typography.label, color: colors.textMuted },
  row: {
    alignItems: 'center',
    borderRadius: radius.badge,
    flexDirection: 'row',
    gap: spacing.compact,
    minHeight: minTouchTarget,
    paddingVertical: spacing.compact,
  },
  rowContent: { alignItems: 'center', flex: 1, flexDirection: 'row', gap: spacing.small },
  rowText: { flex: 1 },
  merchant: { ...typography.bodyStrong, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  amount: { ...typography.bodyStrong, color: colors.text, fontVariant: ['tabular-nums'] },
});
