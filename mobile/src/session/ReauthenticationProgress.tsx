import { BackButton } from '../ui/BackButton';
import { ConnectingView } from '../ui/ConnectingView';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import type { ReauthenticationStep } from './useReauthentication';

/** What the person sees while Google confirms who they are. */
export function ReauthenticationProgress({ step, onBack }: { step: ReauthenticationStep; onBack: () => void }) {
  return (
    <Screen>
      {step === 'connecting' ? (
        <>
          <BackButton onPress={onBack} />
          <ConnectingView />
        </>
      ) : step === 'browser' ? (
        <StatusView detail="Termina de entrar en la ventana del navegador." title="Esperando a Google…" />
      ) : (
        <StatusView detail="Esto suele tardar unos segundos." title="Confirmando tu identidad…" />
      )}
    </Screen>
  );
}
