import { useEffect } from 'react';
import { AccessibilityInfo } from 'react-native';

/** Queued, because the button that had the focus may have just disappeared. */
export const announce = (message: string) =>
  AccessibilityInfo.announceForAccessibilityWithOptions(message, { queue: true });

/** Tells VoiceOver about a change that nobody touched. */
export function useAnnouncement(message: string | null) {
  useEffect(() => {
    if (message) {
      announce(message);
    }
  }, [message]);
}
