import { useLocalSearchParams } from 'expo-router';

import { CardScreen } from '../cards/CardScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

/** Without a card, it adds one. */
export default function Card() {
  const { accountId, cardId } = useLocalSearchParams<{ accountId: string; cardId?: string }>();
  const goBack = useGoBack();
  const session = useSession();
  return session ? <CardScreen accountId={accountId} cardId={cardId} onDone={goBack} session={session} /> : null;
}
