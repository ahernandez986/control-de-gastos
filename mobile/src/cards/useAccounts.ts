import { useFocusEffect } from 'expo-router';
import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { listCreditAccounts, type CreditAccount } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';

/** Loads the accounts each time that the person comes to the screen, also after adding one. */
export function useAccounts(session: Session) {
  const [accounts, setAccounts] = useState<CreditAccount[] | null>(null);
  const [failure, setFailure] = useState<'offline' | 'unavailable' | null>(null);
  const latest = useRef(0);

  const load = useCallback(async () => {
    const request = ++latest.current;
    const { client } = session;
    const result = await callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS);
    // An older answer may arrive after a newer one, without the last account.
    if (request !== latest.current) {
      return;
    }
    if (result.kind === 'ok') {
      setAccounts(result.data.accounts);
      setFailure(null);
    } else {
      setFailure(result.kind === 'no-answer' ? 'offline' : 'unavailable');
    }
  }, [session]);

  useFocusEffect(
    useCallback(() => {
      // It may no longer be empty, and saying so could make the person add the same account again.
      setAccounts((current) => (current?.length ? current : null));
      setFailure(null);
      void load();
    }, [load]),
  );

  const retry = useCallback(() => {
    setFailure(null);
    void load();
  }, [load]);

  return { accounts, failure, retry };
}
