import { Pressable, StyleSheet, Text, View } from 'react-native';

import type { CreditAccount, Transaction } from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { cardDivider } from '../ui/Card';
import { pesos } from '../ui/money';
import { useLargeText } from '../ui/useLargeText';
import { CategoryIcon } from './CategoryIcon';
import { NO_CATEGORY } from './PurchaseFields';
import { CATEGORIES } from './categories';
import { nounOf } from './purchaseForm';

interface Props {
  transaction: Transaction;
  account: CreditAccount;
  divided: boolean;
  /** "Hoy", where no heading says it. It takes the place of the category, which the icon shows. */
  day?: string;
  onPress: () => void;
}

/** A purchase or a refund in a list, which opens its detail. */
export function TransactionRow({ transaction, account, divided, day, onPress }: Props) {
  const { type, merchant, amount, category, cardId, movedByHand } = transaction;
  const largeText = useLargeText();
  const card = account.cards.find(({ id }) => id === cardId);
  const refund = type === 'REFUND';
  const name = refund ? 'Devolución' : category ? CATEGORIES[category] : NO_CATEGORY;
  const details = [...(day ? [day] : []), ...(!day || refund ? [name] : []), ...(card ? [cardName(card)] : [])];
  return (
    <Pressable
      accessibilityHint={`Abre la ${nounOf(type)} para verla, editarla o borrarla.`}
      accessibilityLabel={[
        merchant,
        ...(refund ? [`devolución de ${pesos(amount)}`] : [pesos(amount), name]),
        ...(day ? [day] : []),
        ...(card ? [spokenCard(card)] : []),
        ...(movedByHand ? ['movida a mano'] : []),
      ].join(', ')}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.row, divided && cardDivider, pressed && styles.pressed]}
    >
      <CategoryIcon category={category} refund={refund} />
      <View style={[styles.content, largeText && styles.stacked]}>
        <View style={largeText ? undefined : styles.text}>
          <Text style={styles.merchant}>{merchant}</Text>
          <Text style={styles.detail}>{details.join(' · ')}</Text>
          {movedByHand && <Text style={styles.detail}>Movida a mano</Text>}
        </View>
        <Text style={[styles.amount, refund && styles.refund]}>{pesos(refund ? `-${amount}` : amount)}</Text>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: {
    alignItems: 'center',
    borderRadius: radius.badge,
    flexDirection: 'row',
    gap: spacing.compact,
    minHeight: minTouchTarget,
    paddingVertical: spacing.compact,
  },
  pressed: { backgroundColor: colors.neutralSoft },
  // A long amount goes below the merchant instead of leaving it without room.
  content: { alignItems: 'center', flex: 1, flexDirection: 'row', flexWrap: 'wrap', gap: spacing.small },
  stacked: { alignItems: 'flex-start', flexDirection: 'column', flexWrap: 'nowrap' },
  // Only in a row: in a column the basis would be a height.
  text: { flexBasis: 120, flexGrow: 1, flexShrink: 1 },
  merchant: { ...typography.bodyStrong, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  amount: { ...typography.bodyStrong, color: colors.text, fontVariant: ['tabular-nums'] },
  refund: { color: colors.primary },
});
