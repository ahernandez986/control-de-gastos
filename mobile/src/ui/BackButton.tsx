import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import { Pressable, StyleSheet, View } from 'react-native';

import { colors, iconBox, spacing } from '../theme/tokens';

/** At the top of the screens without a bar. */
export function BackButton({ onPress, disabled = false }: { onPress: () => void; disabled?: boolean }) {
  return (
    <View style={styles.header}>
      <Pressable
        accessibilityLabel="Regresar"
        accessibilityRole="button"
        accessibilityState={{ disabled }}
        disabled={disabled}
        onPress={onPress}
        style={({ pressed }) => [styles.back, pressed && styles.pressed, disabled && styles.disabled]}
      >
        <ChevronLeft color={colors.text} size={20} strokeWidth={2} />
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  header: { paddingHorizontal: spacing.large, paddingTop: spacing.small },
  back: {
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
});
