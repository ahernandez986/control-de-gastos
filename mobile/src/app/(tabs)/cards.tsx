import { useRouter } from 'expo-router';

import { CardsScreen } from '../../cards/CardsScreen';
import { useSession } from '../../session/SessionProvider';

export default function Cards() {
  const router = useRouter();
  const session = useSession();
  return session ? <CardsScreen onAdd={() => router.push('/new-account')} session={session} /> : null;
}
