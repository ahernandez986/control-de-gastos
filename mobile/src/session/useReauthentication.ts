import { useCallback, useEffect, useRef, useState } from 'react';

import { reauthenticate, type ReauthenticationFailure } from './reauthenticate';
import type { Session } from './session';

export type Permission = { permission: string; expiresAt: number };

export type ReauthenticationStep = 'connecting' | 'browser' | 'finishing';

/** Confirms the identity with Google, once at a time, and says in which step it is. */
export function useReauthentication(baseUrl: string, session: Session) {
  const [step, setStep] = useState<ReauthenticationStep | null>(null);
  const busy = useRef(false);
  const open = useRef(true);

  useEffect(() => {
    open.current = true;
    return () => {
      open.current = false;
    };
  }, []);

  /** Null if it was already running. */
  const confirmIdentity = useCallback(async (): Promise<Permission | ReauthenticationFailure | null> => {
    if (busy.current) {
      return null;
    }
    busy.current = true;
    setStep('connecting');
    const result = await reauthenticate(baseUrl, session, {
      onBrowser: () => {
        setStep('browser');
        return open.current;
      },
      onReturn: () => setStep('finishing'),
    }).catch((): ReauthenticationFailure => ({ reason: 'failed' }));
    busy.current = false;
    setStep(null);
    return result;
  }, [baseUrl, session]);

  return { step, confirmIdentity };
}
