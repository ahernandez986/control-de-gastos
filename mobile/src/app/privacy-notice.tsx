import { useRouter } from 'expo-router';

import { PrivacyNoticeScreen } from '../privacy/PrivacyNoticeScreen';

export default function PrivacyNotice() {
  const router = useRouter();
  return <PrivacyNoticeScreen onBack={() => (router.canGoBack() ? router.back() : router.replace('/'))} />;
}
