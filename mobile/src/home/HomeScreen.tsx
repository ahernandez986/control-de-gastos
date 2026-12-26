import { useState } from 'react';
import { ActivityIndicator, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { AccountSummary, CreditAccount, TransactionType } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { PeriodDates } from '../cards/PeriodDates';
import { BANKS } from '../cards/labels';
import { useAccounts } from '../cards/useAccounts';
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
import { useAnnouncement } from '../ui/useAnnouncement';
import { useSeen } from '../ui/useSeen';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { AccountDetails, LimitProgress, inDays } from './AccountDetails';
import { useSummary } from './useSummary';

const SAVED = { PURCHASE: 'Tu compra se guardó.', REFUND: 'Tu devolución se guardó.' };
const SAVED_EARLIER = {
  PURCHASE: 'Tu compra se guardó en un corte anterior, así que no suma al actual.',
  REFUND: 'Tu devolución se guardó en un corte anterior, así que no resta al actual.',
};
const NO_DETAILS = 'No pudimos cargar el detalle de tu corte. Tu gasto sí está actualizado.';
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
  onTransaction: (id: string) => void;
  /** Opens all the ones of that account. */
  onTransactions: (accountId: string) => void;
}

/** Both answers must tell the same: one of them may have arrived before a change, or failed. */
const agrees = ({ spent, currentPeriod }: CreditAccount, today: string, summary: AccountSummary) =>
  summary.spent === spent && summary.today === today && summary.period.cutoff === currentPeriod.cutoff;

export function HomeScreen(props: Props) {
  const { session, accountId, saved, onAccount, onAddAccount, onCards, onTransaction, onTransactions } = props;
  const { data, failure, loading, retry } = useAccounts(session);
  const seen = useSeen(saved?.id);
  const open = data?.accounts.filter(({ archived }) => !archived) ?? [];
  const account =
    open.find(({ id }) => id === accountId) ?? open.find(({ id }) => id === data?.lastUsed?.accountId) ?? open[0];
  const details = useSummary(session, account?.id);
  // Until the app closes. Nothing is stored: the reminder lasts 4 days at most.
  const [hidden, setHidden] = useState<string[]>([]);
  const summary =
    account && data && details.summary && agrees(account, data.today, details.summary) ? details.summary : null;
  const updating = loading || details.loading;
  const slow = useSlow(account !== undefined && updating);
  useAnnouncement(slow ? SLOW_MESSAGE : null);
  const outdated = !updating && (failure !== null || details.failed || !summary);
  const retryBoth = () => {
    retry();
    void details.retry();
  };
  const savedBanner = saved && !seen && (
    <Banner message={{ text: (saved.earlierPeriod ? SAVED_EARLIER : SAVED)[saved.type] }} />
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
          <Banner message={outdated ? { text: failure ? NOT_UPDATED : NO_DETAILS, failed: true } : null} />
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
          {updating && (
            <View style={styles.loading}>
              <ActivityIndicator accessibilityElementsHidden color={colors.primary} />
              <Text style={[styles.note, styles.loadingText]}>{slow ? SLOW_MESSAGE : 'Actualizando tu gasto…'}</Text>
            </View>
          )}
          {/* Not while it may be out of date: the person could record the same purchase again. */}
          {!loading && !failure && account.spent === '0.00' && !summary?.latest.length && (
            <Text style={styles.note}>Tu corte va en ceros. Registra una compra con el botón +.</Text>
          )}
          {summary && (
            <AccountDetails
              account={account}
              isHidden={(period) => hidden.includes(`${account.id} ${period}`)}
              onAll={() => onTransactions(account.id)}
              onHide={(period) => setHidden((current) => [...current, `${account.id} ${period}`])}
              onTransaction={onTransaction}
              summary={summary}
            />
          )}
        </ScrollView>
      ) : data ? (
        <NoAccounts archived={data.accounts.length > 0} onAdd={onAddAccount} onCards={onCards} />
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
