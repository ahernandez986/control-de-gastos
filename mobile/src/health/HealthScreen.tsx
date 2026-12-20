import { useEffect } from 'react';
import {
  AccessibilityInfo,
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { colors, fontSize, minTouchTarget, radius, spacing } from '../theme/tokens';
import { useHealth, type HealthState } from './useHealth';

interface Message {
  icon?: string;
  title: string;
  detail: string;
  color: string;
  action?: string;
}

const MESSAGES: Record<HealthState, Message> = {
  loading: {
    title: 'Conectando con el servidor…',
    detail: 'Esto suele tardar unos segundos.',
    color: colors.text,
  },
  slow: {
    title: 'El servidor está iniciando…',
    detail: 'Puede tardar cerca de un minuto. No cierres la app.',
    color: colors.text,
  },
  available: {
    icon: '✓',
    title: 'Servidor disponible',
    detail: 'La app está conectada.',
    color: colors.success,
    action: 'Comprobar de nuevo',
  },
  unavailable: {
    icon: '!',
    title: 'Servidor no disponible',
    detail: 'El servidor respondió, pero no puede atenderte ahora. Intenta de nuevo en unos minutos.',
    color: colors.danger,
    action: 'Reintentar',
  },
  unreachable: {
    icon: '!',
    title: 'Sin conexión con el servidor',
    detail: 'No pudimos comunicarnos con el servidor. Revisa tu conexión o intenta más tarde.',
    color: colors.danger,
    action: 'Reintentar',
  },
  unconfigured: {
    icon: '!',
    title: 'Falta configurar el servidor',
    detail:
      'Esta versión de la app no tiene una dirección válida del servidor. Instala una versión actualizada o avisa al responsable de la app.',
    color: colors.danger,
  },
};

export function HealthScreen() {
  const { state, retry } = useHealth();
  const { icon, title, detail, color, action } = MESSAGES[state];

  useEffect(() => {
    // Queued, because the button that had the focus may have just disappeared.
    AccessibilityInfo.announceForAccessibilityWithOptions(`${title} ${detail}`, { queue: true });
  }, [title, detail]);

  return (
    <SafeAreaView style={styles.screen}>
      <ScrollView contentContainerStyle={styles.content}>
        <Text accessibilityRole="header" style={styles.title}>
          Control de Gastos
        </Text>
        <View style={styles.card}>
          {icon ? (
            <Text accessible={false} style={[styles.icon, { color }]}>
              {icon}
            </Text>
          ) : (
            <ActivityIndicator accessibilityLabel="Cargando" color={colors.primary} size="large" />
          )}
          <Text accessibilityRole="header" style={[styles.heading, { color }]}>
            {title}
          </Text>
          <Text style={styles.detail}>{detail}</Text>
          {action && (
            <Pressable
              accessibilityRole="button"
              onPress={retry}
              style={({ pressed }) => [styles.button, pressed && styles.pressed]}
            >
              <Text style={styles.buttonText}>{action}</Text>
            </Pressable>
          )}
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: colors.background },
  content: { flexGrow: 1, justifyContent: 'center', padding: spacing.large, gap: spacing.large },
  title: { color: colors.text, fontSize: fontSize.title, fontWeight: '700', textAlign: 'center' },
  card: {
    alignItems: 'center',
    backgroundColor: colors.surface,
    borderRadius: radius,
    gap: spacing.medium,
    padding: spacing.large,
  },
  icon: { fontSize: fontSize.title, fontWeight: '700' },
  heading: { fontSize: fontSize.heading, fontWeight: '600', textAlign: 'center' },
  detail: { color: colors.textMuted, fontSize: fontSize.body, textAlign: 'center' },
  button: {
    alignItems: 'center',
    backgroundColor: colors.primary,
    borderRadius: radius,
    justifyContent: 'center',
    minHeight: minTouchTarget,
    paddingHorizontal: spacing.large,
    paddingVertical: spacing.small,
  },
  pressed: { backgroundColor: colors.primaryPressed },
  buttonText: { color: colors.onPrimary, fontSize: fontSize.body, fontWeight: '600', textAlign: 'center' },
});
