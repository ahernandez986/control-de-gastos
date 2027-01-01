import KeyRound from 'lucide-react-native/icons/key-round';
import { StyleSheet, Text, View } from 'react-native';

import type { ActiveCaptureToken } from '../api/generated';
import { describeFailure } from '../session/reauthenticationFailures';
import { ReauthenticationProgress } from '../session/ReauthenticationProgress';
import type { Session } from '../session/session';
import { useDemo } from '../session/SessionProvider';
import { colors, spacing, typography } from '../theme/tokens';
import { BackButton } from '../ui/BackButton';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { confirm } from '../ui/confirm';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { timeAgo } from '../ui/dates';
import { FormScreen } from '../ui/FormScreen';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { useAnnouncement } from '../ui/useAnnouncement';
import { useInFront } from '../ui/useInFront';
import { SLOW_MESSAGE, useSlow } from '../ui/useSlow';
import { useCaptureToken } from './useCaptureToken';

const TITLE = 'Conectar Atajos';
const SCOPE = 'Este token solo puede registrar compras. No puede leer tus datos.';
const REPLACED = 'El token actual dejará de funcionar y tendrás que cambiarlo en Atajos.';

interface Props {
  baseUrl: string;
  session: Session;
  onBack: () => void;
  onOpenGuide: () => void;
}

export function CaptureScreen(props: Props) {
  return useDemo() ? <InTheDemo onBack={props.onBack} /> : <CaptureToken {...props} />;
}

function InTheDemo({ onBack }: { onBack: () => void }) {
  return (
    <FormScreen message={null} onBack={onBack}>
      <Title />
      <Card>
        <Text style={styles.cardText}>
          El demo no puede conectar Atajos, porque crear un token pide confirmar tu identidad con Google.
        </Text>
      </Card>
    </FormScreen>
  );
}

function CaptureToken({ baseUrl, session, onBack, onOpenGuide }: Props) {
  const capture = useCaptureToken(baseUrl, session);
  const { step, status, unavailable, message, failure, working, token } = capture;
  const slow = useSlow(working !== null);

  if (step) {
    return <ReauthenticationProgress onBack={onBack} step={step} />;
  }
  if (failure) {
    const { retry, ...text } = describeFailure(failure, 'No cambiamos nada.');
    return (
      <Screen>
        <StatusView tone="danger" {...text}>
          {retry && <Button label="Reintentar" onPress={() => void capture.create()} />}
          <Button kind={retry ? 'secondary' : 'primary'} label="Regresar" onPress={capture.reset} />
        </StatusView>
      </Screen>
    );
  }
  if (working === 'creating') {
    return (
      <Screen>
        <StatusView detail={slow ? SLOW_MESSAGE : 'No cierres la app.'} title="Creando tu token…" />
      </Screen>
    );
  }
  if (token) {
    const leave = () =>
      capture.copied
        ? capture.forget()
        : confirm(
            '¿Salir sin copiar el token?',
            'No volveremos a mostrarlo. Si no lo copiaste, tendrás que crear otro.',
            'Salir',
            capture.forget,
            true,
          );
    return (
      <FormScreen message={message} onBack={leave}>
        <Created onCopy={() => void capture.copy()} onDone={leave} token={token} />
      </FormScreen>
    );
  }
  if (!status) {
    return (
      <Screen>
        <BackButton onPress={onBack} />
        {unavailable ? (
          <StatusView
            tone="danger"
            {...CONNECTION_MESSAGES[unavailable]}
            // The result of the last action matters more than the connection.
            detail={message ? message.text : CONNECTION_MESSAGES[unavailable].detail}
          >
            <Button label="Reintentar" onPress={capture.retry} />
          </StatusView>
        ) : (
          <ConnectingView />
        )}
      </Screen>
    );
  }

  const { active } = status;
  const askToReplace = () => confirm('¿Crear un token nuevo?', REPLACED, 'Continuar', () => void capture.create());
  const askToRevoke = () =>
    confirm(
      '¿Revocar el token?',
      'Atajos dejará de registrar tus compras hasta que crees otro token y lo cambies ahí.',
      'Revocar',
      () => void capture.revoke(),
      true,
    );
  return (
    <FormScreen
      busy={working !== null}
      message={message ?? (slow ? { text: SLOW_MESSAGE } : null)}
      onBack={onBack}
    >
      <Title />
      <Text style={styles.explanation}>{SCOPE}</Text>
      <Card title="Tu token">
        {active ? <Active token={active} /> : <Text style={styles.cardText}>No tienes un token activo.</Text>}
        {active && (
          <View style={styles.cardAction}>
            <Button
              compact
              disabled={working !== null}
              kind="secondaryDanger"
              label={working ? 'Revocando…' : 'Revocar'}
              onPress={askToRevoke}
              spokenLabel={working ? 'Revocando el token' : 'Revocar el token'}
            />
          </View>
        )}
      </Card>
      <View style={styles.create}>
        <Button
          disabled={working !== null}
          label={active ? 'Crear token nuevo' : 'Crear token'}
          onPress={active ? askToReplace : () => void capture.create()}
        />
        <Text style={styles.note}>Te pediremos confirmar tu identidad con Google.</Text>
        <Button disabled={working !== null} kind="secondary" label="Ver cómo conectar Atajos" onPress={onOpenGuide} />
      </View>
      {active && (
        <Text style={styles.explanation}>
          No vence y sigue funcionando aunque cierres sesión. Si crees que alguien lo tiene, revócalo.
        </Text>
      )}
    </FormScreen>
  );
}

function Title() {
  return (
    <Text accessibilityRole="header" style={styles.title}>
      {TITLE}
    </Text>
  );
}

function Active({ token }: { token: ActiveCaptureToken }) {
  return (
    <View accessible style={styles.active}>
      <Text style={styles.device}>Atajos · {token.deviceName}</Text>
      <Text style={styles.detail}>
        {token.lastUsedAt ? `Último uso ${timeAgo(token.lastUsedAt)}` : 'Sin usar todavía'}
      </Text>
    </View>
  );
}

function Created({ token, onCopy, onDone }: { token: string; onCopy: () => void; onDone: () => void }) {
  const inFront = useInFront();
  useAnnouncement('Token creado. Cópialo ahora: no volveremos a mostrarlo.');
  return (
    <>
      <Text accessibilityRole="header" style={styles.title}>
        Tu token de Atajos
      </Text>
      <Text style={styles.explanation}>
        Cópialo ahora: no volveremos a mostrarlo. No lo compartas, ni tampoco el atajo que lo use.
      </Text>
      <Card>
        <View style={styles.tokenRow}>
          <KeyRound color={colors.primary} size={20} strokeWidth={2} />
          {/* VoiceOver would read 51 characters one by one. */}
          <Text accessibilityLabel="Token oculto para VoiceOver. Usa el botón Copiar token." selectable style={styles.token}>
            {inFront ? token : 'Oculto mientras usas otra app'}
          </Text>
        </View>
      </Card>
      <View style={styles.create}>
        <Button label="Copiar token" onPress={onCopy} />
        <Button kind="secondary" label="Listo" onPress={onDone} />
      </View>
    </>
  );
}

const styles = StyleSheet.create({
  title: { ...typography.title, color: colors.text },
  explanation: { ...typography.description, color: colors.textMuted },
  cardText: { ...typography.body, color: colors.text, paddingVertical: spacing.compact },
  active: { gap: spacing.tiny, paddingVertical: spacing.compact },
  device: { ...typography.bodyStrong, color: colors.text },
  detail: { ...typography.small, color: colors.textMuted },
  cardAction: { paddingBottom: spacing.compact, paddingTop: spacing.tiny },
  create: { gap: spacing.compact },
  note: { ...typography.small, color: colors.textMuted, textAlign: 'center' },
  tokenRow: {
    alignItems: 'center',
    flexDirection: 'row',
    gap: spacing.compact,
    paddingVertical: spacing.compact,
  },
  token: { ...typography.body, color: colors.text, flex: 1 },
});
