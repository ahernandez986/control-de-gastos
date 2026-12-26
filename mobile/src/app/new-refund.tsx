import { useLocalSearchParams, useRouter } from 'expo-router';

import { NewRefundScreen } from '../purchases/NewRefundScreen';
import { useSession } from '../session/SessionProvider';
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
      onSaved={({ id }) => router.dismissTo({ pathname: '/purchase', params: { id: purchaseId, savedRefundId: id } })}
      purchaseId={purchaseId}
      session={session}
    />
  ) : null;
}
