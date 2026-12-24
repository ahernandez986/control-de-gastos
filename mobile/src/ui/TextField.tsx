import CircleAlert from 'lucide-react-native/icons/circle-alert';
import { StyleSheet, Text, TextInput, View, type TextInputProps } from 'react-native';

import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';

interface Props extends Pick<
  TextInputProps,
  'value' | 'onChangeText' | 'keyboardType' | 'maxLength' | 'autoCapitalize' | 'placeholder' | 'editable'
> {
  label: string;
  /** For VoiceOver, when several fields share the same label. */
  spokenLabel?: string;
  hint?: string;
  error?: string;
}

/** A label that is always visible, the field, and its problem below. */
export function TextField({ label, spokenLabel = label, hint, error, ...input }: Props) {
  return (
    <View style={styles.field}>
      {/* The field already says it. */}
      <Text accessibilityElementsHidden importantForAccessibility="no" style={styles.label}>
        {label}
      </Text>
      <TextInput
        accessibilityHint={error ?? hint}
        accessibilityLabel={spokenLabel}
        autoComplete="off"
        autoCorrect={false}
        placeholderTextColor={colors.textMuted}
        style={[styles.input, error !== undefined && styles.invalid]}
        {...input}
      />
      {error !== undefined ? (
        <View accessible style={styles.problem}>
          <CircleAlert color={colors.danger} size={16} strokeWidth={2} />
          <Text style={styles.error}>{error}</Text>
        </View>
      ) : (
        hint && <Text style={styles.hint}>{hint}</Text>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  field: { gap: spacing.small },
  label: { ...typography.label, color: colors.textMuted },
  input: {
    ...typography.body,
    backgroundColor: colors.surface,
    borderColor: colors.inputBorder,
    borderRadius: radius.control,
    borderWidth: 1,
    color: colors.text,
    // With it, iOS moves the text away from the center.
    lineHeight: undefined,
    minHeight: minTouchTarget,
    paddingHorizontal: spacing.compact,
    paddingVertical: spacing.compact,
  },
  invalid: { borderColor: colors.danger, borderWidth: 2 },
  problem: { alignItems: 'center', flexDirection: 'row', gap: spacing.tiny },
  error: { ...typography.small, color: colors.danger, flex: 1 },
  hint: { ...typography.small, color: colors.textMuted },
});
