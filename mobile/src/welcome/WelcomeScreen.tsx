import type { LucideIcon } from 'lucide-react-native';
import Bell from 'lucide-react-native/icons/bell';
import Calendar from 'lucide-react-native/icons/calendar';
import CreditCard from 'lucide-react-native/icons/credit-card';
import Shield from 'lucide-react-native/icons/shield';
import { useEffect } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';

import { usePrivacyNotice } from '../privacy/PrivacyNoticeProvider';
import type { Session } from '../session/session';
import { useSessionState } from '../session/SessionProvider';
import { colors, minTouchTarget, radius, spacing, typography } from '../theme/tokens';
import { Button } from '../ui/Button';
import { ConnectingView } from '../ui/ConnectingView';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useAnnouncement } from '../ui/useAnnouncement';
import { describeFailure } from './failures';
import { GoogleButton } from './GoogleButton';
import { useSignIn } from './useSignIn';

const FEATURES: { icon: LucideIcon; title: string; detail: string }[] = [
  { icon: Bell, title: 'Captura automática', detail: 'Desde las notificaciones de tu banco.' },
  {
    icon: Calendar,
    title: 'Gasto por corte y meses sin intereses',
    detail: 'Sabes cuánto llevas antes de que llegue el estado de cuenta.',
  },
  { icon: Shield, title: 'Sin claves del banco', detail: 'Solo guardamos la terminación de tus tarjetas.' },
];

const DEMO = 'Probar demo sin cuenta';

interface Props {
  baseUrl: string;
  session: Session;
  onOpenNotice: () => void;
}

export function WelcomeScreen({ baseUrl, session, onOpenNotice }: Props) {
  const { load } = usePrivacyNotice();
  const { state, signIn, reset } = useSignIn(baseUrl, session);

  // Starts to wake up the server while the person reads.
  useEffect(() => void load(), [load]);

  if (state.step === 'connecting') {
    return (
      <Screen>
        <ConnectingView />
      </Screen>
    );
  }
  if (state.step === 'browser') {
    return (
      <Screen>
        <StatusView detail="Termina de entrar en la ventana del navegador." title="Esperando a Google…" />
      </Screen>
    );
  }
  if (state.step === 'finishing') {
    return (
      <Screen>
        <StatusView
          detail="Esto suele tardar unos segundos."
          title={state.method === 'demo' ? 'Preparando el demo…' : 'Iniciando tu sesión…'}
        />
      </Screen>
    );
  }
  if (state.step === 'failed' && state.failure.reason !== 'cancelled') {
    const { retry, ...message } = describeFailure(state.failure);
    const demoHelps = state.method === 'google' && !retry;
    return (
      <Screen>
        <StatusView tone="danger" {...message}>
          {retry && <Button label="Reintentar" onPress={() => void signIn(state.method)} />}
          {demoHelps && <Button label={DEMO} onPress={() => void signIn('demo')} />}
          <Button kind={retry || demoHelps ? 'secondary' : 'primary'} label="Volver al inicio" onPress={reset} />
        </StatusView>
      </Screen>
    );
  }
  return (
    <Welcome
      cancelled={state.step === 'failed'}
      onDemo={() => void signIn('demo')}
      onGoogle={() => void signIn('google')}
      onOpenNotice={onOpenNotice}
    />
  );
}

interface WelcomeProps {
  cancelled: boolean;
  onGoogle: () => void;
  onDemo: () => void;
  onOpenNotice: () => void;
}

function Welcome({ cancelled, onGoogle, onDemo, onOpenNotice }: WelcomeProps) {
  const state = useSessionState();
  const ended = state.status === 'signedOut' && state.ended;
  const message = cancelled
    ? 'No terminaste de entrar con Google. Puedes intentarlo cuando quieras.'
    : ended
      ? 'Tu sesión terminó. Para continuar, entra de nuevo.'
      : null;
  useAnnouncement(message);

  return (
    <Screen>
      <ScrollView contentContainerStyle={styles.content}>
        {message && (
          <View style={styles.banner}>
            <Text style={styles.bannerText}>{message}</Text>
          </View>
        )}
        <View style={styles.presentation}>
          <View style={styles.logo}>
            <CreditCard color={colors.onPrimary} size={28} strokeWidth={2} />
          </View>
          <Text accessibilityRole="header" style={styles.name}>
            Control de Gastos
          </Text>
          <Text style={styles.lead}>
            Tus compras con tarjeta de crédito, registradas solas y organizadas por fecha de corte.
          </Text>
          <View style={styles.features}>
            {FEATURES.map(({ icon: Icon, title, detail }) => (
              <View accessible key={title} style={styles.feature}>
                <View style={styles.featureIcon}>
                  <Icon color={colors.primary} size={18} strokeWidth={2} />
                </View>
                <View style={styles.featureText}>
                  <Text style={styles.featureTitle}>{title}</Text>
                  <Text style={styles.featureDetail}>{detail}</Text>
                </View>
              </View>
            ))}
          </View>
        </View>
        <View>
          <View style={styles.consent}>
            <Text style={styles.note}>Al continuar con Google aceptas el</Text>
            {/* Apart from the sentence, because VoiceOver cannot open a link inside a text. */}
            <Pressable accessibilityRole="link" onPress={onOpenNotice} style={styles.link}>
              <Text style={styles.linkText}>Aviso de privacidad</Text>
            </Pressable>
          </View>
          <View style={styles.buttons}>
            <GoogleButton onPress={onGoogle} />
            <Button kind="secondary" label={DEMO} onPress={onDemo} />
          </View>
          <Text style={[styles.note, styles.demoNote]}>
            El demo guarda el modelo de tu dispositivo y las fechas de uso. Se borra después de 24 horas.
          </Text>
        </View>
      </ScrollView>
    </Screen>
  );
}

const styles = StyleSheet.create({
  content: { flexGrow: 1, gap: spacing.extraLarge, justifyContent: 'space-between', padding: spacing.extraLarge },
  banner: { backgroundColor: colors.primarySoft, borderRadius: radius.banner, padding: spacing.medium },
  bannerText: { ...typography.description, color: colors.primaryStrong },
  presentation: { gap: spacing.compact },
  logo: {
    alignItems: 'center',
    backgroundColor: colors.primary,
    borderRadius: radius.card,
    height: 56,
    justifyContent: 'center',
    marginBottom: spacing.medium,
    width: 56,
  },
  name: { ...typography.hero, color: colors.text },
  lead: { ...typography.lead, color: colors.textMuted },
  features: { gap: spacing.large, marginTop: spacing.large },
  feature: { flexDirection: 'row', gap: spacing.medium },
  featureIcon: {
    alignItems: 'center',
    backgroundColor: colors.primarySoft,
    borderRadius: radius.control,
    height: 36,
    justifyContent: 'center',
    width: 36,
  },
  featureText: { flex: 1 },
  featureTitle: { ...typography.bodyStrong, color: colors.text },
  featureDetail: { ...typography.description, color: colors.textMuted },
  note: { ...typography.small, color: colors.textMuted, textAlign: 'center' },
  consent: { alignItems: 'center', columnGap: 4, flexDirection: 'row', flexWrap: 'wrap', justifyContent: 'center' },
  link: { justifyContent: 'center', minHeight: minTouchTarget },
  linkText: { ...typography.small, color: colors.primary, textDecorationLine: 'underline' },
  buttons: { gap: spacing.compact },
  demoNote: { marginTop: spacing.compact },
});
