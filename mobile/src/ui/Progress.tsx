import { StyleSheet, View } from 'react-native';

import { colors, spacing } from '../theme/tokens';

/** Decorative: the amount or the percentage is always written next to it. */
export function Progress({ percent, tone = 'normal' }: { percent: number; tone?: 'normal' | 'warning' | 'danger' }) {
  return (
    <View accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={styles.track}>
      <View style={[styles.bar, { backgroundColor: COLORS[tone], width: `${Math.min(percent, 100)}%` }]} />
    </View>
  );
}

const COLORS = { normal: colors.primary, warning: colors.warning, danger: colors.danger };

const styles = StyleSheet.create({
  track: { backgroundColor: colors.neutralSoft, borderRadius: spacing.tiny, height: spacing.small, overflow: 'hidden' },
  bar: { borderRadius: spacing.tiny, height: '100%' },
});
