import { useCallback } from 'react';
import { AppState } from 'react-native';

import { useWhileFocused } from './useWhileFocused';

/**
 * Runs each time that the person comes to the screen, and when the app returns to it: the day may have
 * changed.
 * @param arrive only when they come to the screen, before `load`
 */
export function useRefresh(load: () => void, arrive?: () => void) {
  useWhileFocused(
    useCallback(() => {
      arrive?.();
      load();
      // Not after `inactive`, such as when the person only looks at a notification.
      let away = false;
      const subscription = AppState.addEventListener('change', (state) => {
        if (state === 'background') {
          away = true;
        } else if (state === 'active' && away) {
          away = false;
          load();
        }
      });
      return () => subscription.remove();
    }, [arrive, load]),
  );
}
