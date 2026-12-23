import type { ReactNode } from 'react';
import { Pressable, StyleSheet, Text } from 'react-native';

import { buttonHeight, colors, radius, spacing, typography } from '../theme/tokens';

interface Props {
  label: string;
  onPress: () => void;
  kind?: 'primary' | 'secondary';
  icon?: ReactNode;
}

export function Button({ label, onPress, kind = 'primary', icon }: Props) {
  const primary = kind === 'primary';
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={({ pressed }) => [
        styles.button,
        primary ? styles.primary : styles.secondary,
        pressed && (primary ? styles.primaryPressed : styles.secondaryPressed),
      ]}
    >
      {icon}
      <Text style={[styles.label, primary && styles.primaryLabel]}>{label}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: {
    alignItems: 'center',
    alignSelf: 'stretch',
    borderRadius: radius.button,
    borderWidth: 1,
    flexDirection: 'row',
    gap: spacing.compact,
    justifyContent: 'center',
    minHeight: buttonHeight,
    paddingHorizontal: spacing.large,
    paddingVertical: spacing.small,
  },
  primary: { backgroundColor: colors.primary, borderColor: colors.primary },
  primaryPressed: { backgroundColor: colors.primaryStrong, borderColor: colors.primaryStrong },
  secondary: { backgroundColor: colors.surface, borderColor: colors.buttonBorder },
  secondaryPressed: { backgroundColor: colors.neutralSoft },
  label: { ...typography.button, color: colors.text, flexShrink: 1, textAlign: 'center' },
  primaryLabel: { color: colors.onPrimary },
});
