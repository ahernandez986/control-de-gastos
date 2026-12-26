import { useRouter } from 'expo-router';

import { TransactionsScreen } from '../../purchases/TransactionsScreen';
import { useSession } from '../../session/SessionProvider';

export default function Transactions() {
  const router = useRouter();
  const session = useSession();
  return session ? (
    <TransactionsScreen
      onAddAccount={() => router.push('/new-account')}
      onCards={() => router.navigate('/cards')}
      onCutoff={(accountId, period) => router.navigate({ pathname: '/cutoff', params: { accountId, period } })}
      onTransaction={(id) => router.navigate({ pathname: '/purchase', params: { id } })}
      session={session}
    />
  ) : null;
}
