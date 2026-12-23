import { useCallback, useEffect, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import {
  listSecurityEvents,
  listSessions,
  revokeOtherSessions,
  revokeSession,
  type SecurityEvent,
  type Session as DeviceSession,
} from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';

export interface SecurityData {
  sessions: DeviceSession[];
  events: SecurityEvent[];
}

type Failure = 'offline' | 'unavailable';

const NOT_CLOSED = 'No pudimos cerrar la sesión. Revisa tu conexión e inténtalo de nuevo.';

async function request({ client }: Session): Promise<SecurityData | Failure> {
  const [sessions, events] = await Promise.all([
    callApi((signal) => listSessions({ client, signal }), SESSION_TIMEOUT_MS),
    callApi((signal) => listSecurityEvents({ client, signal }), SESSION_TIMEOUT_MS),
  ]);
  if (sessions.kind === 'ok' && events.kind === 'ok') {
    return { sessions: sessions.data.sessions, events: events.data.events };
  }
  return sessions.kind === 'no-answer' || events.kind === 'no-answer' ? 'offline' : 'unavailable';
}

export function useSecurity(session: Session) {
  const [data, setData] = useState<SecurityData | null>(null);
  const [failure, setFailure] = useState<Failure | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [closing, setClosing] = useState(false);
  const busy = useRef(false);

  const load = useCallback(
    () =>
      request(session).then((result) => {
        if (typeof result === 'string') {
          setFailure(result);
        } else {
          setData(result);
        }
      }),
    [session],
  );

  useEffect(() => void load(), [load]);

  const retry = useCallback(() => {
    setFailure(null);
    void load();
  }, [load]);

  /** Closes the session with that id, or all the others without one. */
  const close = useCallback(
    async (id?: string) => {
      if (busy.current) {
        return;
      }
      busy.current = true;
      setClosing(true);
      setMessage(null);
      const { client } = session;
      const result = await callApi<unknown>(
        (signal) =>
          id ? revokeSession({ client, path: { id }, signal }) : revokeOtherSessions({ client, signal }),
        SESSION_TIMEOUT_MS,
      );
      // A 404 means that it was already closed.
      const closed = result.kind === 'ok' || (result.kind === 'error' && result.status === 404);
      if (closed) {
        setData(
          (current) =>
            current && {
              ...current,
              sessions: current.sessions.filter((other) => other.current || (id && other.id !== id)),
            },
        );
        await load();
      }
      setMessage(!closed ? NOT_CLOSED : id ? 'La sesión se cerró.' : 'Las demás sesiones se cerraron.');
      setClosing(false);
      busy.current = false;
    },
    [load, session],
  );

  return { data, failure, message, closing, retry, close };
}
