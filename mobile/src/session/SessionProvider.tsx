import { createContext, use, useEffect, useSyncExternalStore, type ReactNode } from 'react';
import { AppState } from 'react-native';

import type { Session, SessionState } from './session';

const SessionContext = createContext<Session | null>(null);

/** `session` is null if the app has no valid address of the server. */
export function SessionProvider({ session, children }: { session: Session | null; children: ReactNode }) {
  useEffect(() => {
    if (!session) {
      return;
    }
    // Notices a session that was closed elsewhere, or a demo that ended, when the person opens the app.
    void session.restore().then(() => session.check());
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        void session.check();
      }
    });
    return () => subscription.remove();
  }, [session]);

  return <SessionContext value={session}>{children}</SessionContext>;
}

export function useSession(): Session | null {
  return use(SessionContext);
}

const SIGNED_OUT: SessionState = { status: 'signedOut', ended: false };
const never = () => () => {};

export function useSessionState(): SessionState {
  const session = useSession();
  return useSyncExternalStore(session?.subscribe ?? never, session?.getState ?? (() => SIGNED_OUT));
}
