import { useLocalSearchParams } from 'expo-router';

import { PurchaseScreen } from '../purchases/PurchaseScreen';
import { useSession } from '../session/SessionProvider';
import { announce } from '../ui/useAnnouncement';
import { useGoBack } from '../ui/useGoBack';

export default function Purchase() {
  // Only an identifier. No link from outside brings it (native-intent).
  const { id } = useLocalSearchParams<{ id: string }>();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <PurchaseScreen
      id={id}
      onBack={goBack}
      onDeleted={() => {
        announce('La compra se borró.');
        goBack();
      }}
      session={session}
    />
  ) : null;
}
