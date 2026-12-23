import { useCallback, useRef, useState } from 'react';

import { usePrivacyNotice } from '../privacy/PrivacyNoticeProvider';
import type { Session } from '../session/session';
import { signInToDemo, signInWithGoogle, type SignInFailure, type SignInResult } from '../session/signIn';

export type SignInMethod = 'google' | 'demo';

export type SignInState =
  | { step: 'idle' }
  | { step: 'connecting' | 'browser' | 'finishing'; method: SignInMethod }
  | { step: 'failed'; method: SignInMethod; failure: SignInFailure };

export function useSignIn(baseUrl: string, session: Session) {
  const { notice: shown, load } = usePrivacyNotice();
  const [state, setState] = useState<SignInState>({ step: 'idle' });
  const busy = useRef(false);

  const signIn = useCallback(
    async (method: SignInMethod) => {
      if (busy.current) {
        return;
      }
      busy.current = true;
      setState({ step: 'connecting', method });

      const attempt = async (): Promise<SignInResult> => {
        // The server is awake after this, so the login code does not expire while it starts.
        const current = await load();
        if (typeof current === 'string') {
          return { reason: current };
        }
        if (method === 'demo') {
          setState({ step: 'finishing', method });
          return signInToDemo(baseUrl);
        }
        setState({ step: 'browser', method });
        // The version on the screen before the button was pressed, even if it just changed.
        return signInWithGoogle(baseUrl, (shown ?? current).version, () =>
          setState({ step: 'finishing', method }),
        );
      };

      const result = await attempt().catch((): SignInFailure => ({ reason: 'failed' }));
      const failure: SignInFailure | null =
        'reason' in result
          ? result
          : (await session.start(result.tokens, result.requestedAt))
            ? null
            : { reason: 'unavailable' };
      busy.current = false;
      if (failure) {
        setState({ step: 'failed', method, failure });
      }
    },
    [baseUrl, load, session, shown],
  );

  const reset = useCallback(() => setState({ step: 'idle' }), []);

  return { state, signIn, reset };
}
