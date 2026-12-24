import ChevronDown from 'lucide-react-native/icons/chevron-down';
import ChevronUp from 'lucide-react-native/icons/chevron-up';
import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { Choice, type Option } from './Choice';

interface Props<T extends string> {
  label: string;
  options: Option<T>[];
  value: T | null;
  /** While nothing is chosen. */
  placeholder: string;
  onChange: (value: T) => void;
  disabled?: boolean;
}

/** Shows only what is chosen, for a long list that people rarely change. */
export function ExpandableChoice<T extends string>({
  label,
  options,
  value,
  placeholder,
  onChange,
  disabled = false,
}: Props<T>) {
  const [open, setOpen] = useState(false);
  const chosen = options.find((option) => option.value === value);
  const Icon = open ? ChevronUp : ChevronDown;
  return (
    <View style={styles.group}>
      <Text accessibilityElementsHidden importantForAccessibility="no" style={styles.label}>
        {label}
      </Text>
      <Pressable
        accessibilityHint={open ? 'Oculta las opciones.' : 'Muestra las opciones.'}
        accessibilityLabel={`${label}: ${chosen ? (chosen.spoken ?? chosen.label) : placeholder}`}
        accessibilityRole="button"
        accessibilityState={{ disabled, expanded: open }}
        disabled={disabled}
        onPress={() => setOpen(!open)}
        style={({ pressed }) => [styles.field, pressed && styles.pressed, disabled && styles.disabled]}
      >
        <Text style={[styles.value, !chosen && styles.placeholder]}>{chosen?.label ?? placeholder}</Text>
        <Icon color={colors.textMuted} size={20} strokeWidth={2} />
      </Pressable>
      {open && (
        <Choice
          disabled={disabled}
          hiddenLabel
          label={label}
          onChange={(next) => {
            onChange(next);
            setOpen(false);
          }}
          options={options}
          stacked
          value={value}
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  group: { gap: spacing.small },
  label: { ...typography.label, color: colors.textMuted },
  field: {
    alignItems: 'center',
    backgroundColor: colors.surface,
    borderColor: colors.inputBorder,
    borderRadius: radius.control,
    borderWidth: 1,
    flexDirection: 'row',
    gap: spacing.small,
    minHeight: minTouchTarget,
    paddingHorizontal: spacing.compact,
    paddingVertical: spacing.small,
  },
  pressed: { backgroundColor: colors.neutralSoft },
  disabled: { opacity: 0.5 },
  value: { ...typography.body, color: colors.text, flex: 1 },
  placeholder: { color: colors.textMuted },
});
