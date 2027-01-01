import { useRouter } from 'expo-router';

import { getBaseUrl } from '../api/baseUrl';
import { CaptureScreen } from '../capture/CaptureScreen';
import { useSession } from '../session/SessionProvider';
import { useGoBack } from '../ui/useGoBack';

export default function ConnectShortcuts() {
  const router = useRouter();
  const goBack = useGoBack();
  const session = useSession();
  const baseUrl = getBaseUrl();
  return baseUrl && session ? (
    <CaptureScreen
      baseUrl={baseUrl}
      onBack={goBack}
      onOpenGuide={() => router.push('/shortcut-guide')}
      session={session}
    />
  ) : null;
}
