import { useFocusEffect } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { AppState } from 'react-native';

import { callApi } from '../api/callApi';
import { listCreditAccounts, type CreditAccountList } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';

/**
 * Loads the accounts and their spending each time that the person comes to the screen, also after adding
 * one, and when the app returns to it: the day may have changed.
 */
export function useAccounts(session: Session) {
  const [data, setData] = useState<CreditAccountList | null>(null);
  const [failure, setFailure] = useState<'offline' | 'unavailable' | null>(null);
  const [loading, setLoading] = useState(true);
  const latest = useRef(0);

  const load = useCallback(async () => {
    const request = ++latest.current;
    setLoading(true);
    const { client } = session;
    const result = await callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS);
    // An older answer may arrive after a newer one, without the last account.
    if (request !== latest.current) {
      return;
    }
    setLoading(false);
    if (result.kind === 'ok') {
      setData(result.data);
      setFailure(null);
    } else {
      setFailure(result.kind === 'no-answer' ? 'offline' : 'unavailable');
    }
  }, [session]);

  useFocusEffect(
    useCallback(() => {
      // It may no longer be empty, and saying so could make the person add the same account again.
      setData((current) => (current?.accounts.length ? current : null));
      setFailure(null);
      void load();
      // Not after `inactive`, such as when the person only looks at a notification.
      let away = false;
      const subscription = AppState.addEventListener('change', (state) => {
        if (state === 'background') {
          away = true;
        } else if (state === 'active' && away) {
          away = false;
          void load();
        }
      });
      return () => subscription.remove();
    }, [load]),
  );

  const retry = useCallback(() => {
    setFailure(null);
    void load();
  }, [load]);

  return { data, accounts: data?.accounts ?? null, failure, loading, retry, reload: load };
}
