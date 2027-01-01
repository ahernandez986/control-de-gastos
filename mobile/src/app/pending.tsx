import { useLocalSearchParams, useRouter } from 'expo-router';

import { savedText } from '../home/HomeScreen';
import { PendingScreen } from '../pending/PendingScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function Pending() {
  // Only identifiers, from the screen that completes one. No link from outside brings them (native-intent).
  const { savedId, savedType, earlier } = useLocalSearchParams<{ savedId?: string; savedType?: string; earlier?: string }>();
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <PendingScreen
      onBack={goBack}
      onComplete={(id) => router.push({ pathname: '/complete-pending', params: { id } })}
      saved={
        savedId
          ? { id: savedId, text: savedText(savedType === 'REFUND' ? 'REFUND' : 'PURCHASE', earlier === 'yes') }
          : undefined
      }
      session={session}
    />
  ) : null;
}
