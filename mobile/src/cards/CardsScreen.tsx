import CreditCardIcon from 'lucide-react-native/icons/credit-card';
import Plus from 'lucide-react-native/icons/plus';
import Smartphone from 'lucide-react-native/icons/smartphone';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CreditAccount, CreditCard } from '../api/generated';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { Banner } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { calendarDate } from '../ui/dates';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useLargeText } from '../ui/useLargeText';
import { MAX_ACCOUNTS } from './accountForm';
import { BANKS, CARD_TYPES, pesos, spokenEnding } from './labels';
import { useAccounts } from './useAccounts';

export const ESTIMATED = 'Las fechas son estimadas. Confírmalas con tu estado de cuenta.';
export const CALENDAR_UNKNOWN = 'Pueden cambiar cuando se publiquen los días inhábiles de ese año.';

const NOT_UPDATED = 'No pudimos actualizar tus cuentas. Quizá no veas los últimos cambios.';

export function CardsScreen({ session, onAdd }: { session: Session; onAdd: () => void }) {
  const { accounts, failure, retry } = useAccounts(session);
  const canAdd = accounts !== null && accounts.length > 0 && accounts.length < MAX_ACCOUNTS;

  return (
    <Screen edges={['top', 'left', 'right']}>
      <DemoBanner />
      <View style={styles.header}>
        <Text accessibilityRole="header" style={styles.title}>
          Tarjetas
        </Text>
        {canAdd && (
          <Pressable
            accessibilityLabel="Agregar cuenta"
            accessibilityRole="button"
            onPress={onAdd}
            style={({ pressed }) => [styles.add, pressed && styles.addPressed]}
          >
            <Plus color={colors.onPrimary} size={18} strokeWidth={2} />
            <Text style={styles.addText}>Cuenta</Text>
          </Pressable>
        )}
      </View>
      {accounts === null ? (
        failure ? (
          <StatusView tone="danger" {...CONNECTION_MESSAGES[failure]}>
            <Button label="Reintentar" onPress={retry} />
          </StatusView>
        ) : (
          <ConnectingView />
        )
      ) : accounts.length === 0 ? (
        <StatusView
          announced={false}
          detail="Agrega tu tarjeta de crédito para ver cuándo corta y cuándo se paga."
          icon={CreditCardIcon}
          title="Aún no tienes cuentas"
        >
          <Button label="Agregar cuenta" onPress={onAdd} />
        </StatusView>
      ) : (
        <ScrollView contentContainerStyle={styles.content}>
          <Banner message={failure ? { text: NOT_UPDATED, failed: true } : null} />
          {failure && <Button compact kind="secondary" label="Reintentar" onPress={retry} />}
          {accounts.map((account) => (
            <Account account={account} key={account.id} />
          ))}
          {accounts.some(({ currentPeriod }) => !currentPeriod.confirmed) && (
            <Text style={styles.note}>{ESTIMATED}</Text>
          )}
          {accounts.length >= MAX_ACCOUNTS && (
            <Text style={styles.note}>Llegaste al máximo de {MAX_ACCOUNTS} cuentas.</Text>
          )}
        </ScrollView>
      )}
    </Screen>
  );
}

function Account({ account }: { account: CreditAccount }) {
  const largeText = useLargeText();
  const { currentPeriod: period, notificationEnding, spendingLimit } = account;
  const estimated = period.confirmed ? '' : ' estimado';
  return (
    <Card>
      <View style={styles.name}>
        <Text style={styles.bank}>{BANKS[account.bank]}</Text>
        <Text accessibilityRole="header" style={styles.alias}>
          {account.alias}
        </Text>
        <Text style={styles.detail}>
          {spendingLimit ? `Límite de gasto: ${pesos(spendingLimit)}` : 'Sin límite de gasto'}
        </Text>
      </View>
      <View style={[styles.dates, largeText && styles.stacked, cardDivider]}>
        <DateOf label={`Corte${estimated}`} value={calendarDate(period.cutoff)} />
        <DateOf label="Pago estimado" value={calendarDate(period.paymentDue)} />
      </View>
      {!period.calendarKnown && <Text style={[styles.detail, styles.gap]}>{CALENDAR_UNKNOWN}</Text>}
      {period.partial && (
        <Text style={[styles.partial, styles.gap]}>Corte parcial: cuenta desde el {calendarDate(period.start)}.</Text>
      )}
      {notificationEnding && <Ending ending={notificationEnding} name="Cuenta" />}
      {account.cards.map((card) => (
        <Ending detail={card.alias} ending={card.ending} key={card.id} name={CARD_TYPES[card.type]} type={card.type} />
      ))}
    </Card>
  );
}

function DateOf({ label, value }: { label: string; value: string }) {
  return (
    <View accessible style={styles.date}>
      <Text style={styles.detail}>{label}</Text>
      <Text style={styles.value}>{value}</Text>
    </View>
  );
}

interface EndingProps {
  name: string;
  ending: string;
  detail?: string;
  type?: CreditCard['type'];
}

function Ending({ name, ending, detail, type }: EndingProps) {
  const Icon = type === 'VIRTUAL' ? Smartphone : CreditCardIcon;
  return (
    <View
      accessibilityLabel={[name, spokenEnding(ending), detail].filter(Boolean).join(', ')}
      accessible
      style={[styles.row, cardDivider]}
    >
      <Icon color={colors.primary} size={20} strokeWidth={2} />
      <View style={styles.rowText}>
        <Text style={styles.value}>
          {name} •• {ending}
        </Text>
        {detail && <Text style={styles.detail}>{detail}</Text>}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    alignItems: 'center',
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.small,
    justifyContent: 'space-between',
    paddingHorizontal: spacing.large,
    paddingTop: spacing.large,
  },
  title: { ...typography.title, color: colors.text },
  add: {
    alignItems: 'center',
    backgroundColor: colors.primary,
    borderRadius: minTouchTarget / 2,
    flexDirection: 'row',
    gap: spacing.tiny,
    minHeight: minTouchTarget,
    paddingHorizontal: spacing.medium,
  },
  addPressed: { backgroundColor: colors.primaryStrong },
  addText: { ...typography.label, color: colors.onPrimary },
  content: { gap: spacing.medium, padding: spacing.large },
  name: { gap: spacing.tiny, paddingVertical: spacing.compact },
  bank: { ...typography.small, color: colors.textMuted },
  alias: { ...typography.subtitle, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  dates: { flexDirection: 'row', gap: spacing.compact, paddingVertical: spacing.compact },
  stacked: { flexDirection: 'column' },
  date: { flexGrow: 1, gap: spacing.tiny },
  value: { ...typography.bodyStrong, color: colors.text },
  partial: {
    ...typography.small,
    alignSelf: 'flex-start',
    backgroundColor: colors.primarySoft,
    borderRadius: radius.badge,
    color: colors.primaryStrong,
    overflow: 'hidden',
    paddingHorizontal: spacing.small,
    paddingVertical: spacing.tiny,
  },
  gap: { marginBottom: spacing.compact },
  row: { alignItems: 'center', flexDirection: 'row', gap: spacing.compact, paddingVertical: spacing.compact },
  rowText: { flex: 1 },
  note: { ...typography.small, color: colors.textMuted },
});
