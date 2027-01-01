import type { LucideIcon } from 'lucide-react-native';
import Ban from 'lucide-react-native/icons/ban';
import Car from 'lucide-react-native/icons/car';
import Clapperboard from 'lucide-react-native/icons/clapperboard';
import GraduationCap from 'lucide-react-native/icons/graduation-cap';
import HeartPulse from 'lucide-react-native/icons/heart-pulse';
import House from 'lucide-react-native/icons/house';
import Package from 'lucide-react-native/icons/package';
import Plane from 'lucide-react-native/icons/plane';
import Receipt from 'lucide-react-native/icons/receipt';
import Repeat from 'lucide-react-native/icons/repeat';
import Undo2 from 'lucide-react-native/icons/undo-2';
import Shirt from 'lucide-react-native/icons/shirt';
import ShoppingCart from 'lucide-react-native/icons/shopping-cart';
import Utensils from 'lucide-react-native/icons/utensils';
import { StyleSheet, View } from 'react-native';

import type { Category } from '../api/generated';
import { colors, iconBox, radius } from '../theme/tokens';

const ICONS: Record<Category, LucideIcon> = {
  GROCERIES: ShoppingCart,
  RESTAURANTS: Utensils,
  TRANSPORT: Car,
  HEALTH: HeartPulse,
  HOME: House,
  ONLINE_SHOPPING: Package,
  CLOTHING: Shirt,
  ENTERTAINMENT: Clapperboard,
  SUBSCRIPTIONS: Repeat,
  EDUCATION: GraduationCap,
  TRAVEL: Plane,
  OTHER: Receipt,
};

interface Props {
  category?: Category;
  refund?: boolean;
  cancelled?: boolean;
}

/** Decorative: VoiceOver always reads the category, and that it is a refund or cancelled is always written next to it. */
export function CategoryIcon({ category, refund = false, cancelled = false }: Props) {
  const Icon = cancelled ? Ban : refund ? Undo2 : category ? ICONS[category] : Receipt;
  return (
    <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={[styles.box, cancelled && styles.cancelled]}>
      <Icon color={cancelled ? colors.textMuted : colors.primary} size={18} strokeWidth={2} />
    </View>
  );
}

const styles = StyleSheet.create({
  box: {
    alignItems: 'center',
    backgroundColor: colors.primarySoft,
    borderRadius: radius.control,
    height: iconBox.medium,
    justifyContent: 'center',
    width: iconBox.medium,
  },
  cancelled: { backgroundColor: colors.neutralSoft },
});
