import Plus from 'lucide-react-native/icons/plus';
import { Pressable, StyleSheet, View } from 'react-native';

import { colors, minTouchTarget, radius } from '../theme/tokens';

/** In the middle of the bar. It opens a form, so it is a button and not a tab. */
export function AddButton({ label, onPress }: { label: string; onPress: () => void }) {
  return (
    <View style={styles.place}>
      <Pressable
        accessibilityLabel={label}
        accessibilityRole="button"
        onPress={onPress}
        style={({ pressed }) => [styles.button, pressed && styles.pressed]}
      >
        <Plus color={colors.onPrimary} size={24} strokeWidth={2} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  // It takes no more than it needs, to leave room for the names of the tabs.
  place: { alignItems: 'center', justifyContent: 'center' },
  button: {
    alignItems: 'center',
    backgroundColor: colors.primary,
    borderRadius: radius.card,
    height: minTouchTarget + 4,
    justifyContent: 'center',
    width: minTouchTarget + 4,
  },
  pressed: { backgroundColor: colors.primaryStrong },
});
