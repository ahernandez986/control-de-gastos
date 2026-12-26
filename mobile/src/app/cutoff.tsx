import { useLocalSearchParams } from 'expo-router';

import { CutoffScreen } from '../purchases/CutoffScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function Cutoff() {
  const { accountId, period } = useLocalSearchParams<{ accountId: string; period: string }>();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <CutoffScreen accountId={accountId} onDone={goBack} period={Number(period)} session={session} />
  ) : null;
}
