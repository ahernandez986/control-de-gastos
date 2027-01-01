import { Pressable, StyleSheet, Text, View } from 'react-native';

import type { CreditAccount, Transaction } from '../api/generated';
import { cardName, spokenCard } from '../cards/labels';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { cardDivider } from '../ui/Card';
import { isNegative, pesos } from '../ui/money';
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
  /** Which one it is in this period, for a purchase of an earlier one. */
  installment?: { number: number; amount: string };
  onPress: () => void;
}

/** A purchase or a refund in a list, which opens its detail. */
export function TransactionRow({ transaction, account, divided, day, installment, onPress }: Props) {
  const { type, merchant, amount, category, cardId, movedByHand, installments, counted, status } = transaction;
  const cancelled = status === 'CANCELLED';
  const largeText = useLargeText();
  const card = account.cards.find(({ id }) => id === cardId);
  const refund = type === 'REFUND';
  const own = refund ? `-${amount}` : amount;
  // What it adds to the total of the list, which is not always the whole amount.
  const shown = installment?.amount ?? counted ?? own;
  const partial = shown !== own;
  const plan = cancelled ? null : installment ? `Mensualidad ${installment.number} de ${installments}` : installments && `${installments} MSI`;
  const spokenPlan = installment ? `mensualidad ${installment.number} de ${installments}, ` : installments ? `a ${installments} meses, cuenta ` : '';
  // The one that completes a purchase cancels its installments, so it may not subtract anything.
  const effect = !refund || isNegative(shown) ? null : shown === '0.00' ? 'No cambia el total' : 'Suma en su corte';
  const spokenEffect = shown === '0.00' ? 'no cambia el total' : `${effect ? 'suma' : 'resta'} ${pesos(shown.replace('-', ''))} en su corte`;
  const spokenAmount = cancelled
    ? `compra cancelada de ${pesos(amount)}, no suma`
    : refund
      ? `devolución de ${pesos(amount)}${partial ? `, ${spokenEffect}` : ''}`
      : `${spokenPlan}${pesos(shown)}${partial ? ` de ${pesos(amount)}` : ''}`;
  const name = cancelled ? 'Cancelada · no suma' : refund ? 'Devolución' : category ? CATEGORIES[category] : NO_CATEGORY;
  const details = [...(day ? [day] : []), ...(!day || refund || cancelled ? [name] : []), ...(card ? [cardName(card)] : [])];
  return (
    <Pressable
      accessibilityHint={`Abre la ${nounOf(type)} para verla${cancelled ? '' : ', editarla'} o borrarla.`}
      accessibilityLabel={[
        merchant,
        spokenAmount,
        ...(refund || cancelled ? [] : [name]),
        ...(day ? [day] : []),
        ...(card ? [spokenCard(card)] : []),
        ...(movedByHand ? ['movida a mano'] : []),
      ].join(', ')}
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [styles.row, divided && cardDivider, pressed && styles.pressed]}
    >
      <CategoryIcon cancelled={cancelled} category={category} refund={refund} />
      <View style={[styles.content, largeText && styles.stacked]}>
        <View style={largeText ? undefined : styles.text}>
          <View style={styles.heading}>
            <Text style={[styles.merchant, cancelled && styles.cancelled]}>{merchant}</Text>
            {plan && (
              <View style={styles.badge}>
                <Text style={styles.plan}>{plan}</Text>
              </View>
            )}
          </View>
          <Text style={styles.detail}>{details.join(' · ')}</Text>
          {effect && <Text style={styles.detail}>{effect}</Text>}
          {movedByHand && <Text style={styles.detail}>Movida a mano</Text>}
        </View>
        <View style={!largeText && styles.amounts}>
          <Text style={[styles.amount, refund && !effect && styles.refund, cancelled && [styles.cancelled, styles.crossed]]}>{pesos(shown)}</Text>
          {partial && <Text style={[styles.detail, styles.figures]}>de {pesos(amount)}</Text>}
        </View>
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
  heading: { alignItems: 'center', columnGap: spacing.small, flexDirection: 'row', flexWrap: 'wrap', rowGap: spacing.tiny },
  merchant: { ...typography.bodyStrong, color: colors.text, flexShrink: 1 },
  badge: { backgroundColor: colors.primarySoft, borderRadius: radius.badge, paddingHorizontal: spacing.small },
  plan: { ...typography.tab, color: colors.primaryStrong },
  amounts: { alignItems: 'flex-end' },
  figures: { fontVariant: ['tabular-nums'] },
  detail: { ...typography.small, color: colors.textMuted },
  amount: { ...typography.bodyStrong, color: colors.text, fontVariant: ['tabular-nums'] },
  refund: { color: colors.primary },
  cancelled: { color: colors.textMuted },
  crossed: { textDecorationLine: 'line-through' },
});
