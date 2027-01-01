import { getBaseUrl } from '../api/baseUrl';
import { GuideScreen } from '../capture/GuideScreen';
import { useGoBack } from '../ui/useGoBack';

export default function ShortcutGuide() {
  const goBack = useGoBack();
  const baseUrl = getBaseUrl();
  return baseUrl ? <GuideScreen baseUrl={baseUrl} onBack={goBack} /> : null;
}
