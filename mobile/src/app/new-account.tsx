import { NewAccountScreen } from '../cards/NewAccountScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function NewAccount() {
  const goBack = useGoBack();
  const session = useSession();
  return session ? <NewAccountScreen onDone={goBack} session={session} /> : null;
}
