import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';

import { callApi } from '../api/callApi';
import { listCreditAccounts, type CreditAccount } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';

/** Loads the accounts each time that the person comes to the screen, also after adding one. */
export function useAccounts(session: Session) {
  const [accounts, setAccounts] = useState<CreditAccount[] | null>(null);
  const [failure, setFailure] = useState<'offline' | 'unavailable' | null>(null);

  const load = useCallback(async () => {
    const { client } = session;
    const result = await callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS);
    if (result.kind === 'ok') {
      setAccounts(result.data.accounts);
      setFailure(null);
    } else {
      setFailure(result.kind === 'no-answer' ? 'offline' : 'unavailable');
    }
  }, [session]);

  useFocusEffect(useCallback(() => void load(), [load]));

  const retry = useCallback(() => {
    setFailure(null);
    void load();
  }, [load]);

  return { accounts, failure, retry };
}
