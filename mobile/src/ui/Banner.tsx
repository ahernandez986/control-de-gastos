import { StyleSheet, Text, View } from 'react-native';

import { colors, radius, spacing, typography } from '../theme/tokens';
import { useAnnouncement } from './useAnnouncement';

/** What happened with the last action, when it does not need a whole screen. */
export function Banner({ message }: { message: string | null }) {
  useAnnouncement(message);
  return message ? (
    <View style={styles.banner}>
      <Text style={styles.text}>{message}</Text>
    </View>
  ) : null;
}

const styles = StyleSheet.create({
  banner: { backgroundColor: colors.primarySoft, borderRadius: radius.banner, padding: spacing.medium },
  text: { ...typography.description, color: colors.primaryStrong },
});
