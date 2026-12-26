import { useRouter } from 'expo-router';

import type { Transaction } from '../api/generated';
import { NewPurchaseScreen } from '../purchases/NewPurchaseScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function NewPurchase() {
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  const toTab = (tab: '/' | '/cards', params = {}) => {
    if (router.canDismiss()) {
      router.dismissAll();
    }
    router.navigate({ pathname: tab, params });
  };
  const toPurchase = ({ id, type, accountId }: Transaction, earlierPeriod: boolean) =>
    toTab('/', { accountId, savedId: id, savedType: type, earlier: earlierPeriod ? 'yes' : 'no' });
  return session ? (
    <NewPurchaseScreen
      onAddAccount={() => router.push('/new-account')}
      onBack={goBack}
      onCards={() => toTab('/cards')}
      onHome={() => toTab('/')}
      onSaved={toPurchase}
      session={session}
    />
  ) : null;
}
