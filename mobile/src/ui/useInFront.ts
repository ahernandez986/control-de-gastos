import { useEffect, useState } from 'react';
import { AppState } from 'react-native';

/** False as soon as the person starts to leave the app, before iOS takes the picture for its app switcher. */
export function useInFront(): boolean {
  const [inFront, setInFront] = useState(true);
  useEffect(() => {
    const subscription = AppState.addEventListener('change', (state) => setInFront(state === 'active'));
    return () => subscription.remove();
  }, []);
  return inFront;
}
