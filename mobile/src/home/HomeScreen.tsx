import { useEffect, useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { AccountSummary, CreditAccount, TransactionType } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { PeriodDates } from '../cards/PeriodDates';
import { BANKS } from '../cards/labels';
import { useAccounts } from '../cards/useAccounts';
import { PendingAlert } from '../pending/PendingAlert';
import { usePending } from '../pending/usePending';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, spacing, typography } from '../theme/tokens';
import { Banner } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { ExpandableChoice } from '../ui/ExpandableChoice';
import { totalOf } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { announce, useAnnouncement } from '../ui/useAnnouncement';
import { useSeen } from '../ui/useSeen';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { AccountDetails, LimitProgress, inDays } from './AccountDetails';
import { useSummary } from './useSummary';

const SAVED = { PURCHASE: 'Tu compra se guardó.', REFUND: 'Tu devolución se guardó.' };
const SAVED_EARLIER = {
  PURCHASE: 'Tu compra se guardó en un corte anterior, así que no suma al actual.',
  REFUND: 'Tu devolución se guardó en un corte anterior, así que no resta al actual.',
};
export const savedText = (type: TransactionType, earlierPeriod: boolean): string =>
  (earlierPeriod ? SAVED_EARLIER : SAVED)[type];

const NO_DETAILS = 'No pudimos cargar el detalle de tu corte. Tu gasto sí está actualizado.';
const OLD_DETAILS = 'No pudimos actualizar el detalle de tu corte. Quizá no veas lo más reciente.';
const UPDATING = 'Actualizando tu gasto…';
const UPDATED = 'Tu corte está actualizado.';
const NOT_UPDATED = 'No pudimos actualizar tu gasto. Quizá no veas los últimos movimientos.';

/** The purchase or the refund that brought the person here. */
export interface SavedTransaction {
  id: string;
  type: TransactionType;
  earlierPeriod: boolean;
}

interface Props {
  session: Session;
  /** The account to show. By default, the last one used. */
  accountId?: string;
  saved?: SavedTransaction;
  onAccount: (accountId: string) => void;
  onAddAccount: () => void;
  onCards: () => void;
  /** Opens what waits for the person. */
  onPending: () => void;
  onTransaction: (id: string) => void;
  /** Opens all the ones of that account. */
  onTransactions: (accountId: string) => void;
}

/** Both answers must tell the same: one of them may have arrived before a change, or failed. */
const agrees = ({ spent, spendingLimit, currentPeriod }: CreditAccount, today: string, summary: AccountSummary) =>
  summary.spent === spent &&
  summary.today === today &&
  summary.limit?.amount === spendingLimit &&
  summary.period.cutoff === currentPeriod.cutoff &&
  summary.period.paymentDue === currentPeriod.paymentDue;

export function HomeScreen(props: Props) {
  const { session, accountId, saved, onAccount, onAddAccount, onCards, onPending, onTransaction, onTransactions } = props;
  const { data, failure, loading, retry } = useAccounts(session);
  const pending = usePending(session);
  const seen = useSeen(saved?.id);
  const open = data?.accounts.filter(({ archived }) => !archived) ?? [];
  const account =
    open.find(({ id }) => id === accountId) ?? open.find(({ id }) => id === data?.lastUsed?.accountId) ?? open[0];
  const details = useSummary(session, account?.id);
  // Until the app closes. Nothing is stored: the reminder lasts 4 days at most.
  const [hidden, setHidden] = useState<string[]>([]);
  const summary =
    account && data && details.summary && agrees(account, data.today, details.summary) ? details.summary : null;
  const settled = !loading && !details.loading;
  // Both arrived, but something changed between them, such as the day or a purchase from another phone.
  const differs = settled && !failure && !details.failed && details.summary !== null && !summary;
  /** The one that differed, whose answer the app asks for again. Only once: after that, the person decides. */
  const [rejected, setRejected] = useState<AccountSummary | null>(null);
  if (differs && !rejected) {
    setRejected(details.summary);
  } else if (summary && rejected) {
    setRejected(null);
  }
  const repeating = differs && rejected === details.summary;
  const [retrying, setRetrying] = useState(false);
  const updating = !settled || repeating;
  const slow = useSlow(account !== undefined && updating);
  const outdated = !updating && (failure !== null || details.failed || !summary);
  // The button that they pressed disappears, so VoiceOver tells what happens.
  useAnnouncement(slow ? SLOW_MESSAGE : retrying && !updating && !outdated ? UPDATED : null);
  const { retry: retryDetails } = details;
  useEffect(() => {
    if (repeating) {
      retry();
      void retryDetails();
    }
  }, [repeating, retry, retryDetails]);
  const retryBoth = () => {
    announce(UPDATING);
    setRetrying(true);
    retry();
    void retryDetails();
    pending.retry();
  };
  const problem = failure || differs ? NOT_UPDATED : summary ? OLD_DETAILS : NO_DETAILS;
  const savedBanner = saved && !seen && (
    <Banner message={{ text: savedText(saved.type, saved.earlierPeriod) }} />
  );

  return (
    <Screen edges={['top', 'left', 'right']}>
      <DemoBanner />
      <Text accessibilityRole="header" style={styles.title}>
        Tu corte actual
      </Text>
      {!account && savedBanner && <View style={styles.banner}>{savedBanner}</View>}
      {account ? (
        <ScrollView contentContainerStyle={styles.content}>
          {savedBanner}
          <Banner message={outdated ? { text: problem, failed: true } : null} />
          {outdated && <Button compact kind="secondary" label="Reintentar" onPress={retryBoth} />}
          {open.length > 1 && (
            <ExpandableChoice
              label="Cuenta"
              onChange={onAccount}
              options={open.map(({ id, alias, bank }) => ({ value: id, label: `${alias} · ${BANKS[bank]}` }))}
              placeholder=""
              value={account.id}
            />
          )}
          <Spending account={account} named={open.length === 1} summary={summary} />
          {/* One message and one button are enough for the same failure. */}
          <PendingAlert hideProblem={outdated} onReview={onPending} pending={pending} />
          {updating && (
            <View style={styles.loading}>
              <ActivityIndicator accessibilityElementsHidden color={colors.primary} />
              <Text style={[styles.note, styles.loadingText]}>{slow ? SLOW_MESSAGE : UPDATING}</Text>
            </View>
          )}
          {/* Not while it may be out of date: the person could record the same purchase again. */}
          {!updating && !outdated && summary?.latest.length === 0 && account.spent === '0.00' && (
            <Text style={styles.note}>Tu corte va en ceros. Registra una compra con el botón +.</Text>
          )}
          {summary && (
            <AccountDetails
              account={account}
              // Another account starts folded.
              key={account.id}
              isHidden={(period) => hidden.includes(`${account.id} ${period}`)}
              onAll={() => onTransactions(account.id)}
              onHide={(period) => setHidden((current) => [...current, `${account.id} ${period}`])}
              onTransaction={onTransaction}
              summary={summary}
            />
          )}
        </ScrollView>
      ) : data ? (
        <NoAccounts
          archived={data.accounts.length > 0}
          onAdd={onAddAccount}
          onCards={onCards}
          top={<PendingAlert onReview={onPending} pending={pending} />}
        />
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

const capitalized = (text: string) => text.charAt(0).toUpperCase() + text.slice(1);

interface SpendingProps {
  account: CreditAccount;
  /** When nothing above says which account it is. */
  named: boolean;
  /** Null while it is not known. */
  summary: AccountSummary | null;
}

function Spending({ account: { alias, bank, spent, currentPeriod }, named, summary }: SpendingProps) {
  const { label, amount } = totalOf(spent);
  return (
    <Card>
      <View accessible style={styles.spending}>
        {named && (
          <Text style={styles.detail}>
            {alias} · {BANKS[bank]}
          </Text>
        )}
        <Text style={styles.label}>{label}</Text>
        <Text adjustsFontSizeToFit numberOfLines={1} style={styles.amount}>{amount}</Text>
        <Text style={styles.detail}>Es lo que has registrado hasta hoy; puede no coincidir con tu banco.</Text>
      </View>
      {summary?.limit && <LimitProgress limit={summary.limit} />}
      <PeriodDates period={currentPeriod} untilCutoff={summary ? capitalized(inDays(summary.daysToCutoff)) : undefined} />
    </Card>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text, padding: spacing.large, paddingBottom: 0 },
  banner: { paddingHorizontal: spacing.large, paddingTop: spacing.medium },
  content: { gap: spacing.medium, padding: spacing.large },
  spending: { gap: spacing.tiny, paddingVertical: spacing.compact },
  label: { ...typography.label, color: colors.textMuted, paddingTop: spacing.small },
  amount: { ...typography.amount, color: colors.text, fontVariant: ['tabular-nums'] },
  detail: { ...typography.small, color: colors.textMuted },
  loading: { alignItems: 'center', flexDirection: 'row', gap: spacing.small },
  loadingText: { flex: 1 },
  note: { ...typography.description, color: colors.textMuted },
});
