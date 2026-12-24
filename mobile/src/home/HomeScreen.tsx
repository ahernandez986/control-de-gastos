import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CreditAccount } from '../api/generated';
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
import { pesos } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';

const SAVED = 'Tu compra se guardó.';
const SAVED_EARLIER = 'Tu compra se guardó en un corte anterior, así que no suma al actual.';
const NOT_UPDATED = 'No pudimos actualizar tu gasto. Quizá no veas las últimas compras.';

/** The purchase that brought the person here. */
export interface SavedPurchase {
  id: string;
  earlierPeriod: boolean;
}

interface Props {
  session: Session;
  /** The account to show. By default, the last one used. */
  accountId?: string;
  saved?: SavedPurchase;
  onAccount: (accountId: string) => void;
  onAddAccount: () => void;
  onCards: () => void;
}

export function HomeScreen({ session, accountId, saved, onAccount, onAddAccount, onCards }: Props) {
  const { data, failure, loading, retry } = useAccounts(session);
  const seen = useSeen(saved?.id);
  const open = data?.accounts.filter(({ archived }) => !archived) ?? [];
  const account =
    open.find(({ id }) => id === accountId) ?? open.find(({ id }) => id === data?.lastUsed?.accountId) ?? open[0];
  const savedBanner = saved && !seen && (
    <Banner message={{ text: saved.earlierPeriod ? SAVED_EARLIER : SAVED }} />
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
          <Banner message={failure ? { text: NOT_UPDATED, failed: true } : null} />
          {failure && <Button compact kind="secondary" label="Reintentar" onPress={retry} />}
          {open.length > 1 && (
            <ExpandableChoice
              label="Cuenta"
              onChange={onAccount}
              options={open.map(({ id, alias, bank }) => ({ value: id, label: `${alias} · ${BANKS[bank]}` }))}
              placeholder=""
              value={account.id}
            />
          )}
          <Spending account={account} named={open.length === 1} />
          {loading && <Text style={styles.note}>Actualizando tu gasto…</Text>}
          {/* Not while it may be out of date: the person could record the same purchase again. */}
          {!loading && !failure && account.spent === '0.00' && (
            <Text style={styles.note}>Aún no hay compras en este corte. Registra una con el botón +.</Text>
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

/** Whether the person already left the screen with that message. */
function useSeen(id: string | undefined): boolean {
  const [seen, setSeen] = useState<string>();
  useFocusEffect(useCallback(() => () => setSeen(id), [id]));
  return id !== undefined && seen === id;
}

interface SpendingProps {
  account: CreditAccount;
  /** When nothing above says which account it is. */
  named: boolean;
}

function Spending({ account: { alias, bank, spent, currentPeriod }, named }: SpendingProps) {
  return (
    <Card>
      <View accessible style={styles.spending}>
        {named && (
          <Text style={styles.detail}>
            {alias} · {BANKS[bank]}
          </Text>
        )}
        <Text style={styles.label}>Gasto del corte</Text>
        <Text adjustsFontSizeToFit numberOfLines={1} style={styles.amount}>{pesos(spent)}</Text>
        <Text style={styles.detail}>Es lo que has registrado; puede no coincidir con tu banco.</Text>
      </View>
      <PeriodDates period={currentPeriod} />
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
  note: { ...typography.description, color: colors.textMuted },
});
