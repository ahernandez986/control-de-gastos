import { Pressable, StyleSheet, Text } from 'react-native';

import { colors, minTouchTarget, typography } from '../theme/tokens';

interface Props {
  label: string;
  onPress: () => void;
  disabled?: boolean;
}

/** A destructive action that opens a screen or an alert to explain it. */
export function DangerTextButton({ label, onPress, disabled = false }: Props) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [styles.button, (pressed || disabled) && styles.pressed]}
    >
      <Text style={styles.label}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: { alignItems: 'center', alignSelf: 'stretch', justifyContent: 'center', minHeight: minTouchTarget },
  pressed: { opacity: 0.6 },
  label: { ...typography.bodyStrong, color: colors.danger, textAlign: 'center' },
});
