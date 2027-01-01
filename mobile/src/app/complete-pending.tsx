import { useLocalSearchParams, useRouter } from 'expo-router';

import { CompleteScreen } from '../pending/CompleteScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function CompletePending() {
  // Only an identifier. No link from outside brings it (native-intent).
  const { id } = useLocalSearchParams<{ id: string }>();
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  return session ? (
    <CompleteScreen
      id={id}
      onAddAccount={() => router.push('/new-account')}
      onBack={goBack}
      onCards={() => {
        router.dismissAll();
        router.navigate('/cards');
      }}
      onSaved={(type, earlierPeriod) =>
        router.dismissTo({
          pathname: '/pending',
          params: { savedId: id, savedType: type, earlier: earlierPeriod ? 'yes' : 'no' },
        })
      }
      session={session}
    />
  ) : null;
}
