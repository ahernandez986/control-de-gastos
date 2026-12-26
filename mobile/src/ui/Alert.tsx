import CircleAlert from 'lucide-react-native/icons/circle-alert';
import TriangleAlert from 'lucide-react-native/icons/triangle-alert';
import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { colors, radius, spacing, typography } from '../theme/tokens';

interface Props {
  text: string;
  /** `danger` is for what already happened, such as going over the limit. */
  tone?: 'warning' | 'danger';
  /** Below the text, such as a button. */
  children?: ReactNode;
}

/** Something that needs attention. Part of the screen, so VoiceOver reads it in its place and does not announce it. */
export function Alert({ text, tone = 'warning', children }: Props) {
  const danger = tone === 'danger';
  const Icon = danger ? CircleAlert : TriangleAlert;
  return (
    <View style={[styles.alert, danger && styles.danger]}>
      <View accessible style={styles.message}>
        <Icon color={danger ? colors.danger : colors.warning} size={20} strokeWidth={2} />
        <Text style={[styles.text, danger && styles.dangerText]}>{text}</Text>
      </View>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  alert: { backgroundColor: colors.warningSoft, borderRadius: radius.banner, gap: spacing.compact, padding: spacing.medium },
  danger: { backgroundColor: colors.neutralSoft },
  message: { alignItems: 'center', flexDirection: 'row', gap: spacing.compact },
  text: { ...typography.label, color: colors.warning, flex: 1 },
  dangerText: { color: colors.danger },
});
