import LogOut from 'lucide-react-native/icons/log-out';
import { Alert, ScrollView, StyleSheet, Text } from 'react-native';

import { useSession } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { Screen } from '../ui/Screen';

/** Only signs out. The profile, the security screen and the notice arrive in task 2.16. */
export function SettingsScreen() {
  const session = useSession();

  const confirm = () =>
    Alert.alert('¿Cerrar sesión?', 'Si estás usando el demo, no podrás volver a abrirlo.', [
      { text: 'Cancelar', style: 'cancel' },
      { text: 'Cerrar sesión', style: 'destructive', onPress: () => void session?.signOut() },
    ]);

  return (
    <Screen edges={['top', 'left', 'right']}>
      <ScrollView contentContainerStyle={styles.content}>
        <Text accessibilityRole="header" style={styles.title}>
          Ajustes
        </Text>
        <Button
          icon={<LogOut color={colors.text} size={18} strokeWidth={2} />}
          kind="secondary"
          label="Cerrar sesión"
          onPress={confirm}
        />
      </ScrollView>
    </Screen>
  );
}

const styles = StyleSheet.create({
  content: { gap: spacing.medium, padding: spacing.large },
  title: { ...typography.title, color: colors.text },
});
