import { useLocalSearchParams } from 'expo-router';

import { EditAccountScreen } from '../cards/EditAccountScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function EditAccount() {
  const { accountId } = useLocalSearchParams<{ accountId: string }>();
  const goBack = useGoBack();
  const session = useSession();
  return session ? <EditAccountScreen accountId={accountId} onDone={goBack} session={session} /> : null;
}
