import { useLocalSearchParams, useRouter } from 'expo-router';

import { HomeScreen } from '../../home/HomeScreen';
import { useSession } from '../../session/SessionProvider';

export default function Home() {
  const router = useRouter();
  const session = useSession();
  // Only identifiers, from the screen that records a purchase or a refund. No link from outside brings them (native-intent).
  const { accountId, savedId, savedType, earlier } = useLocalSearchParams<{
    accountId?: string;
    savedId?: string;
    savedType?: string;
    earlier?: string;
  }>();
  return session ? (
    <HomeScreen
      accountId={accountId}
      onAccount={(id) => router.setParams({ accountId: id })}
      onAddAccount={() => router.push('/new-account')}
      onCards={() => router.navigate('/cards')}
      onPending={() => router.navigate('/pending')}
      onTransaction={(id) => router.navigate({ pathname: '/purchase', params: { id } })}
      onTransactions={(id) =>
        router.navigate({ pathname: '/transactions', params: { accountId: id, request: String(Date.now()) } })
      }
      saved={
        savedId
          ? { id: savedId, type: savedType === 'REFUND' ? 'REFUND' : 'PURCHASE', earlierPeriod: earlier === 'yes' }
          : undefined
      }
      session={session}
    />
  ) : null;
}
