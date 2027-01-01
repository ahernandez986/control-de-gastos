import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { listPendingNotifications, reviewNotification, type PendingNotificationList } from '../api/generated';
import { ALREADY_REVIEWED } from '../purchases/useNewPurchase';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { useRefresh } from '../ui/useRefresh';
import { useWhileFocused } from '../ui/useWhileFocused';

const DISCARDED = 'La notificación se descartó.';
const REVIEWED = 'Esta notificación ya se había completado o descartado.';
const NO_ANSWER = 'El servidor no respondió, así que no sabemos si se descartó. Inténtalo de nuevo.';
const NOT_DISCARDED = 'El servidor no pudo descartarla. Inténtalo de nuevo en unos minutos.';

/** What waits for the person. Loads it each time that they come to the screen. */
export function usePending({ client }: Session) {
  const [data, setData] = useState<PendingNotificationList | null>(null);
  /** Stays until an attempt succeeds. */
  const [failure, setFailure] = useState<'offline' | 'unavailable' | null>(null);
  const [loading, setLoading] = useState(true);
  const latest = useRef(0);

  const load = useCallback(async () => {
    const request = ++latest.current;
    setLoading(true);
    const result = await callApi((signal) => listPendingNotifications({ client, signal }), SESSION_TIMEOUT_MS);
    // An older answer could show again what the person has just resolved.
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
  }, [client]);
  useRefresh(load);

  const retry = useCallback(() => void load(), [load]);

  return { data, failure, loading, load, retry };
}

/** Discards the ones that the person does not want. `onResolved` runs when the list is no longer like that. */
export function useDiscard({ client }: Session, onResolved: () => Promise<void>) {
  const [message, setMessage] = useState<Message | null>(null);
  const [discarding, setDiscarding] = useState<string | null>(null);
  const busy = useRef(false);
  // It is about the last action here, and not about what the person completes in another screen.
  useWhileFocused(useCallback(() => () => setMessage(null), []));

  const discard = useCallback(
    async (id: string) => {
      if (busy.current) {
        return;
      }
      busy.current = true;
      setDiscarding(id);
      setMessage(null);
      const result = await callApi<unknown>(
        (signal) =>
          reviewNotification({ client, path: { ingestionId: id }, body: { action: 'DISCARD' }, signal }),
        SESSION_TIMEOUT_MS,
      );
      const gone = result.kind === 'error' && (result.status === 404 || result.type === ALREADY_REVIEWED);
      if (result.kind === 'ok' || gone) {
        await onResolved();
      }
      busy.current = false;
      setDiscarding(null);
      if (result.kind === 'ok') {
        setMessage({ text: DISCARDED });
      } else if (gone) {
        setMessage({ text: REVIEWED });
      } else {
        setMessage({ text: result.kind === 'no-answer' ? NO_ANSWER : NOT_DISCARDED, failed: true });
      }
    },
    [client, onResolved],
  );

  return { discard, discarding, message };
}
