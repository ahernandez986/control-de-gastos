import { useIsFocused } from 'expo-router';
import { useEffect } from 'react';

/**
 * Runs the effect each time that the screen becomes the visible one, and its cleanup when it stops being it.
 * Not `useFocusEffect` of the router: right after signing in, Inicio mounts before the router counts it as
 * focused and the event that would tell so never arrives, so nothing loaded until the person changed tabs.
 * @param effect the same function while nothing changes
 */
export function useWhileFocused(effect: () => void | (() => void)) {
  const focused = useIsFocused();
  useEffect(() => (focused ? effect() : undefined), [effect, focused]);
}
