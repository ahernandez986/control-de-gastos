import { useLocalSearchParams, useRouter } from 'expo-router';

import { PurchaseScreen } from '../purchases/PurchaseScreen';
import { nounOf } from '../purchases/purchaseForm';
import { useSession } from '../session/SessionProvider';
import { announce } from '../ui/useAnnouncement';
import { useGoBack } from '../ui/useGoBack';

export default function Purchase() {
  // Only identifiers. No link from outside brings them (native-intent).
  const { id, savedRefundId } = useLocalSearchParams<{ id: string; savedRefundId?: string }>();
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <PurchaseScreen
      id={id}
      onBack={goBack}
      onDeleted={(type) => {
        announce(`La ${nounOf(type)} se borró.`);
        goBack();
      }}
      onOpen={(other) => router.push({ pathname: '/purchase', params: { id: other } })}
      onRefund={() => router.push({ pathname: '/new-refund', params: { purchaseId: id } })}
      savedRefundId={savedRefundId}
      session={session}
    />
  ) : null;
}
