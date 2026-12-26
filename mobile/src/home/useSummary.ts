import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { getAccountSummary, type AccountSummary } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import { useRefresh } from '../ui/useRefresh';

interface Loaded {
  accountId: string;
  /** Null if it never arrived. */
  summary: AccountSummary | null;
  failed: boolean;
}

/**
 * Loads the summary of an account, again each time that the person comes to the screen.
 * @param accountId undefined while the accounts are not known
 */
export function useSummary({ client }: Session, accountId: string | undefined) {
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loading, setLoading] = useState(true);
  const latest = useRef(0);

  const load = useCallback(async () => {
    if (!accountId) {
      return;
    }
    const request = ++latest.current;
    setLoading(true);
    const result = await callApi(
      (signal) => getAccountSummary({ client, path: { accountId }, signal }),
      SESSION_TIMEOUT_MS,
    );
    // The person may have chosen another account meanwhile.
    if (request !== latest.current) {
      return;
    }
    setLoading(false);
    setLoaded((current) =>
      result.kind === 'ok'
        ? { accountId, summary: result.data, failed: false }
        : { accountId, summary: current?.accountId === accountId ? current.summary : null, failed: true },
    );
  }, [accountId, client]);
  useRefresh(load);

  // Never the one of another account, whose request may not have started yet.
  const own = loaded?.accountId === accountId ? loaded : null;
  return { summary: own?.summary ?? null, failed: own?.failed ?? false, loading: loading || !own, retry: load };
}
