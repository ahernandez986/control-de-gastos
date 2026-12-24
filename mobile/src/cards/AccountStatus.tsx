import CreditCardIcon from 'lucide-react-native/icons/credit-card';

import { DemoBanner } from '../session/DemoBanner';
import { Button } from '../ui/Button';
import { ConnectingView } from '../ui/ConnectingView';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';

interface Props {
  state: { name: 'connecting' } | { name: 'failed'; reason: 'offline' | 'unavailable' } | { name: 'gone' };
  /** What no longer exists. */
  what?: 'cuenta' | 'tarjeta';
  onRetry: () => void;
  onDone: () => void;
}

/** While the account of a form cannot be shown. */
export function AccountStatus({ state, what = 'cuenta', onRetry, onDone }: Props) {
  return (
    <Screen>
      <DemoBanner />
      {state.name === 'connecting' ? (
        <ConnectingView>
          <Button kind="secondary" label="Cancelar" onPress={onDone} />
        </ConnectingView>
      ) : state.name === 'failed' ? (
        <StatusView tone="danger" {...CONNECTION_MESSAGES[state.reason]}>
          <Button label="Reintentar" onPress={onRetry} />
          <Button kind="secondary" label="Regresar" onPress={onDone} />
        </StatusView>
      ) : (
        <StatusView
          detail="La eliminaste, quizá desde otro dispositivo."
          icon={CreditCardIcon}
          title={`Esta ${what} ya no existe`}
        >
          <Button label="Ver mis tarjetas" onPress={onDone} />
        </StatusView>
      )}
    </Screen>
  );
}
