import { useLocalSearchParams, useRouter } from 'expo-router';

import { NewRefundScreen } from '../purchases/NewRefundScreen';
import { useSession } from '../session/SessionProvider';
import { announce } from '../ui/useAnnouncement';
import { useGoBack } from '../ui/useGoBack';

export default function NewRefund() {
  // Only an identifier. No link from outside brings it (native-intent).
  const { purchaseId } = useLocalSearchParams<{ purchaseId: string }>();
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <NewRefundScreen
      onBack={goBack}
      onHome={() => {
        router.dismissAll();
        router.navigate('/');
      }}
      onSaved={() => {
        // Its purchase shows it.
        announce('Tu devolución se guardó.');
        goBack();
      }}
      purchaseId={purchaseId}
      session={session}
    />
  ) : null;
}
