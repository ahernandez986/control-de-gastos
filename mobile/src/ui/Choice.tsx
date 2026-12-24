import Check from 'lucide-react-native/icons/check';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { useLargeText } from './useLargeText';

interface Props<T extends string> {
  label: string;
  /** For VoiceOver, when several groups share the same label. */
  spokenLabel?: string;
  options: { value: T; label: string }[];
  /** Null while the person has not chosen. */
  value: T | null;
  onChange: (value: T) => void;
  /** One option per row. */
  stacked?: boolean;
  disabled?: boolean;
}

/** Chooses one of a few options, all of them visible. */
export function Choice<T extends string>({
  label,
  spokenLabel = label,
  options,
  value,
  onChange,
  stacked = false,
  disabled = false,
}: Props<T>) {
  const largeText = useLargeText();
  return (
    <View style={styles.group}>
      <Text style={styles.label}>{label}</Text>
      <View accessibilityRole="radiogroup" style={[styles.options, (stacked || largeText) && styles.stacked]}>
        {options.map((option) => {
          const checked = option.value === value;
          return (
            <Pressable
              accessibilityLabel={`${spokenLabel}: ${option.label}`}
              accessibilityRole="radio"
              accessibilityState={{ checked, disabled }}
              disabled={disabled}
              key={option.value}
              onPress={() => onChange(option.value)}
              style={({ pressed }) => [
                styles.option,
                !(stacked || largeText) && styles.shared,
                (checked || pressed) && styles.checked,
                disabled && !checked && styles.disabled,
              ]}
            >
              {/* Not only the color tells it apart. */}
              {checked && <Check color={colors.primaryStrong} size={16} strokeWidth={2} />}
              <Text style={[styles.text, checked && styles.checkedText]}>{option.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  group: { gap: spacing.small },
  label: { ...typography.label, color: colors.textMuted },
  // If they do not fit in a row, the last ones go below.
  options: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.small },
  stacked: { flexDirection: 'column' },
  option: {
    alignItems: 'center',
    backgroundColor: colors.surface,
    borderColor: colors.inputBorder,
    borderRadius: radius.control,
    borderWidth: 1,
    flexDirection: 'row',
    gap: spacing.tiny,
    justifyContent: 'center',
    minHeight: minTouchTarget,
    paddingHorizontal: spacing.small,
    paddingVertical: spacing.small,
  },
  shared: { flexGrow: 1 },
  checked: { backgroundColor: colors.primarySoft, borderColor: colors.primary },
  disabled: { opacity: 0.5 },
  text: { ...typography.label, color: colors.text, flexShrink: 1, textAlign: 'center' },
  checkedText: { color: colors.primaryStrong },
});
