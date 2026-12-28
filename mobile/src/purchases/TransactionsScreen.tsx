import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import type { LucideIcon } from 'lucide-react-native';
import { useMemo, useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CategoryFilter, CreditAccount, EarlierInstallment, StatementPeriod, Transaction, TransactionList } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { BANKS, cardName, options, spokenCard } from '../cards/labels';
import { useAccounts } from '../cards/useAccounts';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, iconBox, spacing, typography } from '../theme/tokens';
import { Banner } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { calendarDate, dateRange, dayHeading } from '../ui/dates';
import { ExpandableChoice } from '../ui/ExpandableChoice';
import { isNegative, pesos, spokenPesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useAnnouncement } from '../ui/useAnnouncement';
import { useLargeText } from '../ui/useLargeText';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { NO_CATEGORY } from './PurchaseFields';
import { CATEGORIES } from './categories';
import { TransactionRow } from './TransactionRow';
import { useTransactions, type TransactionQuery } from './useTransactions';

const NO_MORE = 'No pudimos cargar más movimientos. Inténtalo de nuevo.';
const NOT_UPDATED = 'No pudimos actualizar tus movimientos. Quizá no veas los últimos cambios.';

const ALL = 'ALL';

/** The rest wait, because they would push the days down. */
const FIRST_EARLIER = 3;

/** The account that the person was looking at in Inicio. */
export interface AskedAccount {
  accountId: string;
  /** Another one each time, because they may ask for the same account again. */
  request: string;
}

interface Props {
  session: Session;
  asked?: AskedAccount;
  onTransaction: (id: string) => void;
  /** Opens the real cutoff of a closed period. */
  onCutoff: (accountId: string, period: number) => void;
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

export function TransactionsScreen({ session, asked, onTransaction, onCutoff, onAddAccount, onCards }: Props) {
  const { data, failure, retry } = useAccounts(session);
  const [chosen, setChosen] = useState<Chosen>({ ...NOTHING, accountId: asked?.accountId ?? null });
  const [answered, setAnswered] = useState(asked?.request);
  if (asked && asked.request !== answered) {
    // Its open period without filters, which is what Inicio shows.
    setAnswered(asked.request);
    setChosen({ ...NOTHING, accountId: asked.accountId });
  }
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
          onCutoff={onCutoff}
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
  onCutoff: (accountId: string, period: number) => void;
  onTransaction: (id: string) => void;
}

function Movements(props: MovementsProps) {
  const { session, account, accounts, chosen, onChoose, onRetryAccounts, onCutoff, onTransaction } = props;
  const { id: accountId, cards } = account;
  const { period, category } = chosen;
  // Someone may have deleted it from another phone.
  const cardId = cards.some(({ id }) => id === chosen.cardId) ? chosen.cardId : null;
  const query = useMemo<TransactionQuery>(
    () => ({ accountId, period, cardId, category }),
    [accountId, period, cardId, category],
  );
  const { list, failure, loading, paging, retry, more } = useTransactions(session, query);
  const slow = useSlow(loading);
  const filtered = cardId !== null || category !== null;
  const refreshing = loading && !paging;
  const problem = paging ? null : failure;
  const connection = problem && CONNECTION_MESSAGES[problem];
  // Without a list nothing is out of date: there is nothing to see.
  const text = connection && !list ? `${connection.title}. ${connection.detail}` : NOT_UPDATED;
  useAnnouncement(slow ? SLOW_MESSAGE : list && !loading ? summaryOf(list, filtered) : null);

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
      <Period
        chosen={period}
        current={account.currentPeriod}
        failed={failure !== null}
        list={list}
        onChange={(next) => onChoose({ accountId, period: next })}
      />
      {list && !list.period.open && (
        <Button
          compact
          kind="secondary"
          label={list.period.confirmed ? 'Corregir corte' : 'Confirmar corte'}
          onPress={() => onCutoff(accountId, list.period.number)}
        />
      )}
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
      {filtered && (
        <Button
          compact
          kind="secondary"
          label="Quitar filtros"
          onPress={() => onChoose({ cardId: null, category: null })}
        />
      )}
      <Banner message={problem || onRetryAccounts ? { text, failed: true } : null} />
      {(problem || onRetryAccounts) && (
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
      {refreshing && (
        <View style={styles.loading}>
          <ActivityIndicator accessibilityElementsHidden color={colors.primary} />
          <Text style={[styles.note, styles.loadingText]}>{slow ? SLOW_MESSAGE : 'Actualizando tus movimientos…'}</Text>
        </View>
      )}
      {list && (
        <>
          <Summary filtered={filtered} list={list} />
          {/* Not while it may be out of date. */}
          {list.count === 0 && list.earlierInstallments.length === 0 && !loading && !failure && (
            <Text style={styles.note}>
              {filtered ? 'Ningún movimiento coincide con los filtros.' : 'No hay movimientos en este corte.'}
            </Text>
          )}
          {list.earlierInstallments.length > 0 && (
            <EarlierInstallments
              account={account}
              found={list.earlierInstallments}
              // Another period starts folded again.
              key={`${accountId} ${list.period.number}`}
              onTransaction={onTransaction}
            />
          )}
          <Days account={account} list={list} onTransaction={onTransaction} />
          {paging && <Banner message={failure ? { text: NO_MORE, failed: true } : null} />}
          {list.nextCursor && (
            <Button
              disabled={loading}
              kind="secondary"
              label={loading && paging ? 'Cargando…' : 'Ver más'}
              onPress={more}
            />
          )}
        </>
      )}
    </ScrollView>
  );
}

interface PeriodProps {
  /** Null while it is not loaded. The arrows stay, so that nobody gets stuck in a period that fails. */
  list: TransactionList | null;
  /** Null for the open one. */
  chosen: number | null;
  current: StatementPeriod;
  failed: boolean;
  onChange: (period: number | null) => void;
}

function Period({ list, chosen, current, failed, onChange }: PeriodProps) {
  const known = list?.period ?? (chosen === null ? current : null);
  const number = known?.number ?? chosen ?? current.number;
  const open = list ? list.period.open : number >= current.number;
  const range = known ? dateRange(known.start, known.cutoff) : failed ? 'Corte sin cargar' : 'Cargando corte…';
  const name = `${open ? 'Corte actual' : 'Corte cerrado'}${!known || known.confirmed ? '' : ', fecha estimada'}`;
  // Null follows the open one, also when it closes and another one opens.
  const next = () => onChange(number + 1 >= current.number ? null : number + 1);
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
      <Arrow disabled={open} icon={ChevronRight} label="Corte siguiente" onPress={next} />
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

/** Both parts of the total, so that it matches the list. */
function countOf({ count, earlierInstallments: { length } }: TransactionList): string {
  const movements = count === 1 ? '1 movimiento' : `${count} movimientos`;
  const earlier = length === 1 ? '1 mensualidad anterior' : `${length} mensualidades anteriores`;
  return length === 0 ? movements : count === 0 ? earlier : `${movements} y ${earlier}`;
}

/** For VoiceOver, after another period or filter. */
const summaryOf = (list: TransactionList, filtered: boolean) =>
  `${countOf(list)}, ${favorOf(list, filtered)}${spokenPesos(totalShown(list, filtered))}${filtered ? ` de ${spokenPesos(list.spent)}` : ''}`;

/** The total of a whole period says that it is in favor. The one of a filter keeps its sign, to compare it. */
const favorOf = ({ total }: TransactionList, filtered: boolean) =>
  !filtered && isNegative(total) ? 'Saldo a favor: ' : '';
const totalShown = ({ total }: TransactionList, filtered: boolean) =>
  !filtered && isNegative(total) ? total.slice(1) : total;

function Summary({ list, filtered }: { list: TransactionList; filtered: boolean }) {
  const largeText = useLargeText();
  return (
    <View accessibilityLabel={summaryOf(list, filtered)} accessible style={[styles.summary, largeText && styles.stacked]}>
      <Text style={[styles.count, !largeText && styles.movements]}>{countOf(list)}</Text>
      <Text style={styles.total}>
        {favorOf(list, filtered)}
        {pesos(totalShown(list, filtered))}
        {filtered && <Text style={styles.count}> de {pesos(list.spent)}</Text>}
      </Text>
    </View>
  );
}

interface EarlierProps {
  account: CreditAccount;
  /** The newest purchase first. */
  found: EarlierInstallment[];
  onTransaction: (id: string) => void;
}

/** What this period owes to purchases of earlier ones. */
function EarlierInstallments({ account, found, onTransaction }: EarlierProps) {
  const [all, setAll] = useState(false);
  return (
    <View style={styles.day}>
      <Text accessibilityRole="header" style={styles.dayName}>
        Mensualidades de compras anteriores
      </Text>
      <Card>
        {(all ? found : found.slice(0, FIRST_EARLIER)).map(({ purchase, ...installment }, index) => (
          <TransactionRow
            account={account}
            day={calendarDate(purchase.date)}
            divided={index > 0}
            installment={installment}
            key={purchase.id}
            onPress={() => onTransaction(purchase.id)}
            transaction={purchase}
          />
        ))}
        {!all && found.length > FIRST_EARLIER && (
          <View style={styles.more}>
            <Button
              compact
              kind="secondary"
              label="Ver más"
              onPress={() => setAll(true)}
              spokenLabel="Ver más mensualidades de compras anteriores"
            />
          </View>
        )}
      </Card>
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
          <TransactionRow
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
  // A long total goes below instead of breaking in two lines.
  summary: { alignItems: 'baseline', flexDirection: 'row', flexWrap: 'wrap', gap: spacing.small },
  stacked: { alignItems: 'flex-start', flexDirection: 'column', flexWrap: 'nowrap' },
  // Only in a row: in a column the basis would be a height.
  movements: { flexBasis: 120, flexGrow: 1, flexShrink: 1 },
  count: { ...typography.description, color: colors.textMuted },
  total: { ...typography.heading, color: colors.text, flexShrink: 1, fontVariant: ['tabular-nums'] },
  day: { gap: spacing.small },
  more: { paddingVertical: spacing.compact },
  dayName: { ...typography.label, color: colors.textMuted },
  loading: { alignItems: 'center', flexDirection: 'row', gap: spacing.small },
  loadingText: { flex: 1 },
});
