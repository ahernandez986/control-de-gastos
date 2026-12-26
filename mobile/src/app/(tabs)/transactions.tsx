import { useLocalSearchParams, useRouter } from 'expo-router';

import { TransactionsScreen } from '../../purchases/TransactionsScreen';
import { useSession } from '../../session/SessionProvider';

export default function Transactions() {
  const router = useRouter();
  const session = useSession();
  // Only identifiers, from Inicio. No link from outside brings them (native-intent).
  const { accountId, request } = useLocalSearchParams<{ accountId?: string; request?: string }>();
  return session ? (
    <TransactionsScreen
      asked={accountId && request ? { accountId, request } : undefined}
      onAddAccount={() => router.push('/new-account')}
      onCards={() => router.navigate('/cards')}
      onCutoff={(accountId, period) => router.navigate({ pathname: '/cutoff', params: { accountId, period } })}
      onTransaction={(id) => router.navigate({ pathname: '/purchase', params: { id } })}
      session={session}
    />
  ) : null;
}
