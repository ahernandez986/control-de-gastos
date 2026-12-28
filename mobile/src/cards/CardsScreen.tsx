import ChevronRight from 'lucide-react-native/icons/chevron-right';
import CreditCardIcon from 'lucide-react-native/icons/credit-card';
import Pencil from 'lucide-react-native/icons/pencil';
import Plus from 'lucide-react-native/icons/plus';
import Smartphone from 'lucide-react-native/icons/smartphone';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import type { CreditAccount, CreditCard } from '../api/generated';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { colors, iconBox, minTouchTarget, spacing, typography } from '../theme/tokens';
import { Banner } from '../ui/Banner';
import { Button } from '../ui/Button';
import { Card, cardDivider } from '../ui/Card';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { pesos, totalOf } from '../ui/money';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { MAX_ACCOUNTS, MAX_CARDS } from './accountForm';
import { BANKS, CARD_TYPES, spokenEnding } from './labels';
import { PeriodDates } from './PeriodDates';
import { useAccounts } from './useAccounts';

export const ESTIMATED = 'Las fechas son estimadas. Confírmalas con tu estado de cuenta.';

const NOT_UPDATED = 'No pudimos actualizar tus cuentas. Quizá no veas los últimos cambios.';

interface Props {
  session: Session;
  onAdd: () => void;
  onEdit: (accountId: string) => void;
  /** Without a card, to add one. */
  onCard: (accountId: string, cardId?: string) => void;
}

export function CardsScreen({ session, onAdd, onEdit, onCard }: Props) {
  const { accounts, failure, retry } = useAccounts(session);
  const active = accounts?.filter(({ archived }) => !archived) ?? [];
  const archived = accounts?.filter((account) => account.archived) ?? [];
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
          {active.length === 0 && <Text style={styles.note}>No tienes cuentas activas.</Text>}
          {active.map((account) => (
            <Account account={account} key={account.id} onCard={onCard} onEdit={onEdit} />
          ))}
          {active.some(({ currentPeriod }) => !currentPeriod.confirmed) && <Text style={styles.note}>{ESTIMATED}</Text>}
          {archived.length > 0 && (
            <Card title="Archivadas">
              {archived.map(({ id, bank, alias }, index) => (
                <Pressable
                  accessibilityHint="Abre la cuenta para restaurarla o eliminarla."
                  accessibilityLabel={`${alias}, ${BANKS[bank]}, archivada`}
                  accessibilityRole="button"
                  key={id}
                  onPress={() => onEdit(id)}
                  style={({ pressed }) => [styles.row, index > 0 && cardDivider, pressed && styles.pressed]}
                >
                  <View style={styles.rowText}>
                    <Text style={styles.value}>{alias}</Text>
                    <Text style={styles.detail}>{BANKS[bank]}</Text>
                  </View>
                  <ChevronRight color={colors.textMuted} size={20} strokeWidth={2} />
                </Pressable>
              ))}
            </Card>
          )}
          {accounts.length >= MAX_ACCOUNTS && (
            <Text style={styles.note}>
              Llegaste al máximo de {MAX_ACCOUNTS} cuentas{archived.length > 0 && ', contando las archivadas'}.
            </Text>
          )}
        </ScrollView>
      )}
    </Screen>
  );
}

type AccountProps = { account: CreditAccount } & Pick<Props, 'onEdit' | 'onCard'>;

function Account({ account, onEdit, onCard }: AccountProps) {
  const { currentPeriod: period, notificationEnding, spendingLimit, spent } = account;
  const total = totalOf(spent);
  return (
    <Card>
      <View style={styles.name}>
        <View style={styles.top}>
          <Text style={[styles.bank, styles.rowText]}>{BANKS[account.bank]}</Text>
          <Pressable
            accessibilityLabel={`Editar la cuenta ${account.alias}`}
            accessibilityRole="button"
            hitSlop={(minTouchTarget - iconBox.medium) / 2}
            onPress={() => onEdit(account.id)}
            style={({ pressed }) => [styles.edit, pressed && styles.pressed]}
          >
            <Pencil color={colors.primary} size={18} strokeWidth={2} />
          </Pressable>
        </View>
        <Text accessibilityRole="header" style={styles.alias}>
          {account.alias}
        </Text>
        <View accessible style={styles.spending}>
          <Text style={styles.detail}>{total.label}</Text>
          <Text style={styles.spent}>{total.amount}</Text>
        </View>
        <Text style={styles.detail}>
          {spendingLimit ? `Límite de gasto: ${pesos(spendingLimit)}` : 'Sin límite de gasto'}
        </Text>
      </View>
      <PeriodDates period={period} />
      {notificationEnding && <Ending ending={notificationEnding} name="Cuenta" />}
      {account.cards.map((card) => (
        <Ending
          detail={card.alias}
          ending={card.ending}
          inactive={!card.active}
          key={card.id}
          name={CARD_TYPES[card.type]}
          onPress={() => onCard(account.id, card.id)}
          type={card.type}
        />
      ))}
      {account.cards.length < MAX_CARDS && (
        <View style={[styles.addCard, cardDivider]}>
          <Button
            compact
            kind="secondary"
            label="Agregar tarjeta a esta cuenta"
            onPress={() => onCard(account.id)}
            spokenLabel={`Agregar tarjeta a la cuenta ${account.alias}`}
          />
        </View>
      )}
    </Card>
  );
}

interface EndingProps {
  name: string;
  ending: string;
  detail?: string;
  type?: CreditCard['type'];
  inactive?: boolean;
  /** The ending of an account of Banorte changes with the account. */
  onPress?: () => void;
}

function Ending({ name, ending, detail, type, inactive, onPress }: EndingProps) {
  const Icon = type === 'VIRTUAL' ? Smartphone : CreditCardIcon;
  const spoken = [name, spokenEnding(ending), detail, inactive && 'desactivada'].filter(Boolean).join(', ');
  const content = (
    <>
      <Icon color={inactive ? colors.textMuted : colors.primary} size={20} strokeWidth={2} />
      <View style={styles.rowText}>
        <Text style={[styles.value, inactive && styles.inactive]}>
          {name} ••{'\u00A0'}
          {ending}
        </Text>
        {detail && <Text style={styles.detail}>{detail}</Text>}
        {inactive && <Text style={styles.detail}>Desactivada</Text>}
      </View>
      {onPress && <ChevronRight color={colors.textMuted} size={20} strokeWidth={2} />}
    </>
  );
  return onPress ? (
    <Pressable
      accessibilityHint="Abre la tarjeta para editarla."
      accessibilityLabel={spoken}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.row, cardDivider, pressed && styles.pressed]}
    >
      {content}
    </Pressable>
  ) : (
    <View accessibilityLabel={spoken} accessible style={[styles.row, cardDivider]}>
      {content}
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
  top: { alignItems: 'center', flexDirection: 'row', gap: spacing.small },
  edit: {
    alignItems: 'center',
    backgroundColor: colors.primarySoft,
    borderRadius: iconBox.medium / 2,
    height: iconBox.medium,
    justifyContent: 'center',
    width: iconBox.medium,
  },
  pressed: { opacity: 0.6 },
  inactive: { color: colors.textMuted },
  addCard: { paddingVertical: spacing.compact },
  bank: { ...typography.small, color: colors.textMuted },
  alias: { ...typography.subtitle, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  spending: { gap: spacing.tiny, paddingVertical: spacing.small },
  spent: { ...typography.subtitle, color: colors.text, fontVariant: ['tabular-nums'] },
  value: { ...typography.bodyStrong, color: colors.text },
  row: {
    alignItems: 'center',
    minHeight: minTouchTarget,
    flexDirection: 'row',
    gap: spacing.compact,
    paddingVertical: spacing.compact,
  },
  rowText: { flex: 1 },
  note: { ...typography.small, color: colors.textMuted },
});
