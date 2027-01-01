import CircleCheck from 'lucide-react-native/icons/circle-check';
import { useState } from 'react';

import type { CreditAccountList, PendingNotification, TransactionType } from '../api/generated';
import { NoAccounts } from '../cards/NoAccounts';
import { useAccounts } from '../cards/useAccounts';
import { MovementForm } from '../purchases/NewPurchaseScreen';
import { useCompletion } from '../purchases/useNewPurchase';
import { DemoBanner } from '../session/DemoBanner';
import type { Session } from '../session/session';
import { Button } from '../ui/Button';
import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { ConnectingView } from '../ui/ConnectingView';
import { Screen } from '../ui/Screen';
import { StatusView } from '../ui/StatusView';
import { Origin, OriginalText } from './PendingScreen';
import { formOfPending } from './pending';
import { usePending } from './usePending';

interface Props {
  session: Session;
  /** Of the notification. */
  id: string;
  onSaved: (type: TransactionType, earlierPeriod: boolean) => void;
  onBack: () => void;
  onAddAccount: () => void;
  onCards: () => void;
}

/** The form of a new purchase, with what the notification said. */
export function CompleteScreen({ session, id, onSaved, onBack, onAddAccount, onCards }: Props) {
  const accounts = useAccounts(session);
  const pending = usePending(session);
  // It stays while the form is open: after an attempt without an answer it may no longer be in the list.
  const [notification, setNotification] = useState<PendingNotification | null>(null);
  const found = pending.data?.notifications.find((item) => item.id === id);
  if (found && !notification) {
    setNotification(found);
  }
  const { data } = accounts;
  const failure = accounts.failure ?? (pending.loading ? null : pending.failure);

  if (notification && data?.accounts.some(({ archived }) => !archived)) {
    return (
      <Form
        data={data}
        notification={notification}
        onBack={onBack}
        onOutdated={() => void accounts.reload()}
        onSaved={onSaved}
        session={session}
      />
    );
  }
  if (pending.data && !found && !notification) {
    return <Reviewed detail="Ya se había completado o descartado." onBack={onBack} />;
  }
  return (
    <Screen>
      <DemoBanner />
      {data && notification ? (
        <NoAccounts archived={data.accounts.length > 0} onAdd={onAddAccount} onCards={onCards}>
          <Button kind="secondary" label="Regresar" onPress={onBack} />
        </NoAccounts>
      ) : failure ? (
        <StatusView tone="danger" {...CONNECTION_MESSAGES[failure]}>
          <Button
            label="Reintentar"
            onPress={() => {
              accounts.retry();
              pending.retry();
            }}
          />
          <Button kind="secondary" label="Regresar" onPress={onBack} />
        </StatusView>
      ) : (
        <ConnectingView>
          <Button kind="secondary" label="Cancelar" onPress={onBack} />
        </ConnectingView>
      )}
    </Screen>
  );
}

function Reviewed({ detail, onBack }: { detail: string; onBack: () => void }) {
  return (
    <Screen>
      <DemoBanner />
      <StatusView detail={detail} icon={CircleCheck} title="Esta notificación ya no está por revisar">
        <Button label="Regresar" onPress={onBack} />
      </StatusView>
    </Screen>
  );
}

interface FormProps extends Pick<Props, 'session' | 'onSaved' | 'onBack'> {
  data: CreditAccountList;
  notification: PendingNotification;
  onOutdated: () => void;
}

function Form({ session, data, notification, onSaved, onBack, onOutdated }: FormProps) {
  const [form] = useState(() => formOfPending(notification, data.accounts));
  const completion = useCompletion(
    session,
    notification.id,
    {
      onSaved: (_, { type = 'PURCHASE', accountId, date }) => {
        const account = data.accounts.find((one) => one.id === accountId);
        onSaved(type, account !== undefined && date < account.currentPeriod.start);
      },
      onOutdated,
    },
    form,
    notification.type,
  );
  if (completion.reviewed) {
    return (
      <Reviewed
        detail="Ya se había completado o descartado. Lo que escribiste ahora no se guardó."
        onBack={onBack}
      />
    );
  }
  return (
    <MovementForm
      // The list tells whether an attempt without an answer arrived.
      canLeave
      data={data}
      onBack={onBack}
      purchase={completion}
      // Never the last one used: the notification is of a certain card.
      usual={null}
      verb="Completar"
    >
      <Origin notification={notification} />
      {notification.text && <OriginalText text={notification.text} />}
    </MovementForm>
  );
}
