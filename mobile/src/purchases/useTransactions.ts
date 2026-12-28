import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { listTransactions, type CategoryFilter, type TransactionList } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import { useRefresh } from '../ui/useRefresh';

export interface TransactionQuery {
  accountId: string;
  /** Null for the open period. */
  period: number | null;
  cardId: string | null;
  category: CategoryFilter | null;
}

interface Loaded {
  query: TransactionQuery;
  list: TransactionList;
}

/**
 * Loads what the person chose to see, again each time that they come to the screen.
 * @param query null while the accounts are not known. The same object while nothing changes.
 */
export function useTransactions({ client }: Session, query: TransactionQuery | null) {
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [failure, setFailure] = useState<'offline' | 'unavailable' | null>(null);
  const [loading, setLoading] = useState(true);
  /** Whether the last request asked for the next page, whose state goes at the end of the list. */
  const [paging, setPaging] = useState(false);
  const latest = useRef(0);

  const request = useCallback(
    async (wanted: TransactionQuery, previous?: TransactionList) => {
      const attempt = ++latest.current;
      setLoading(true);
      setPaging(previous !== undefined);
      setFailure(null);
      const { accountId, period, cardId, category } = wanted;
      const result = await callApi(
        (signal) =>
          listTransactions({
            client,
            query: {
              accountId,
              ...(period !== null && { period }),
              ...(cardId !== null && { cardId }),
              ...(category !== null && { category }),
              ...(previous?.nextCursor && { cursor: previous.nextCursor }),
            },
            signal,
          }),
        SESSION_TIMEOUT_MS,
      );
      // The person may have chosen something else meanwhile.
      if (attempt !== latest.current) {
        return;
      }
      setLoading(false);
      if (result.kind === 'ok') {
        const transactions = [...(previous?.transactions ?? []), ...result.data.transactions];
        // Only the first page brings them.
        const { earlierInstallments } = previous ?? result.data;
        setLoaded({ query: wanted, list: { ...result.data, transactions, earlierInstallments } });
      } else {
        setFailure(result.kind === 'no-answer' ? 'offline' : 'unavailable');
      }
    },
    [client],
  );

  const load = useCallback(() => {
    if (query) {
      void request(query);
    }
  }, [query, request]);
  useRefresh(load);

  // Never the list of another account, period or filter.
  const list = loaded && loaded.query === query ? loaded.list : null;
  const more = useCallback(() => {
    if (query && list?.nextCursor) {
      void request(query, list);
    }
  }, [list, query, request]);

  return { list, failure, loading, paging, retry: load, more };
}
