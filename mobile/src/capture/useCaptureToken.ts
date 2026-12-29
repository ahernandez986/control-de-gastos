import * as Clipboard from 'expo-clipboard';
import { useCallback, useRef, useState } from 'react';

import { callApi, type ApiResult } from '../api/callApi';
import {
  createCaptureToken,
  getCaptureToken,
  revokeCaptureToken,
  type ActiveCaptureToken,
} from '../api/generated';
import type { ReauthenticationFailure } from '../session/reauthenticate';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import { useReauthentication } from '../session/useReauthentication';
import type { Message } from '../ui/Banner';
import { useRefresh } from '../ui/useRefresh';

const TOKEN = /^cdg_ing_[A-Za-z0-9_-]{43}$/;

/** Long enough to paste it in Shortcuts. */
const COPY_LIFETIME_MS = 10 * 60_000;

const CANCELLED: Message = { text: 'No confirmaste tu identidad. No cambiamos nada.' };
const EXPIRED: Message = { text: 'La confirmación venció y no cambiamos nada. Confirma tu identidad de nuevo.' };
const UNKNOWN: Message = {
  text: 'No sabemos si el token se creó. Crea otro: el anterior dejará de funcionar.',
  failed: true,
};
const NOT_CREATED: Message = {
  text: 'El servidor no pudo crear el token. Inténtalo de nuevo en unos minutos.',
  failed: true,
};
const REVOKED: Message = { text: 'El token se revocó. Atajos ya no puede registrar compras.' };
const NOT_REVOKED = {
  'no-answer': 'El servidor no respondió, así que no sabemos si el token se revocó. Inténtalo de nuevo.',
  error: 'El servidor no pudo revocar el token. Inténtalo de nuevo en unos minutos.',
};
const COPIED: Message = { text: 'Token copiado. Pégalo en Atajos en los próximos 10 minutos.' };
const NOT_COPIED: Message = {
  text: 'No pudimos copiar el token. Inténtalo de nuevo, o mantén presionado el texto para copiarlo.',
  failed: true,
};

type Status = { active: ActiveCaptureToken | null };

export function useCaptureToken(baseUrl: string, session: Session) {
  const { step, confirmIdentity } = useReauthentication(baseUrl, session);
  const [status, setStatus] = useState<Status | null>(null);
  const [unavailable, setUnavailable] = useState<'offline' | 'unavailable' | null>(null);
  const [message, setMessage] = useState<Message | null>(null);
  const [failure, setFailure] = useState<ReauthenticationFailure | null>(null);
  const [working, setWorking] = useState<'creating' | 'revoking' | null>(null);
  /** Only in memory, and only until the person leaves the screen. */
  const [token, setToken] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const busy = useRef(false);

  /** Only the answer to the last question counts: an older one could bring back a revoked token. */
  const question = useRef(0);

  const load = useCallback(() => {
    const current = ++question.current;
    return callApi((signal) => getCaptureToken({ client: session.client, signal }), SESSION_TIMEOUT_MS).then(
      (result) => {
        if (current !== question.current) {
          return;
        }
        if (result.kind === 'ok') {
          setStatus({ active: result.data.active ?? null });
          setUnavailable(null);
        } else {
          // An old state could say that a revoked token still works.
          setStatus(null);
          setUnavailable(result.kind === 'no-answer' ? 'offline' : 'unavailable');
        }
      },
    );
  }, [session]);

  // The person comes back from Shortcuts to see whether it worked.
  useRefresh(
    useCallback(() => {
      if (!busy.current) {
        void load();
      }
    }, [load]),
  );

  /** Keeps the message: it may say what to do once the state loads. */
  const retry = useCallback(() => {
    setUnavailable(null);
    void load();
  }, [load]);

  const create = useCallback(async () => {
    if (busy.current) {
      return;
    }
    busy.current = true;
    question.current++;
    setMessage(null);
    setFailure(null);
    const confirmed = await confirmIdentity();
    if (confirmed && 'permission' in confirmed) {
      setWorking('creating');
      const { client } = session;
      const headers = { 'Reauthentication-Permission': confirmed.permission };
      const result = await callApi((signal) => createCaptureToken({ client, headers, signal }), SESSION_TIMEOUT_MS);
      if (result.kind === 'ok' && TOKEN.test(result.data.token)) {
        setToken(result.data.token);
        setStatus({ active: { deviceName: result.data.deviceName, createdAt: result.data.createdAt } });
      } else {
        setMessage(notCreated(result));
        await load();
      }
      setWorking(null);
    } else if (confirmed?.reason === 'cancelled') {
      setMessage(CANCELLED);
    } else {
      setFailure(confirmed);
    }
    busy.current = false;
  }, [confirmIdentity, load, session]);

  const revoke = useCallback(async () => {
    if (busy.current) {
      return;
    }
    busy.current = true;
    question.current++;
    setMessage(null);
    setWorking('revoking');
    const { client } = session;
    const result = await callApi<unknown>((signal) => revokeCaptureToken({ client, signal }), SESSION_TIMEOUT_MS);
    if (result.kind === 'ok') {
      setStatus({ active: null });
      setMessage(REVOKED);
    } else {
      setMessage({ text: NOT_REVOKED[result.kind], failed: true });
    }
    setWorking(null);
    busy.current = false;
  }, [session]);

  const copy = useCallback(async () => {
    if (token) {
      setMessage(null);
      const done = await Clipboard.setStringAsync(token, {
        // Neither the other devices of the person nor whatever they open later should find it.
        ios: { localOnly: true, expiresAt: new Date(Date.now() + COPY_LIFETIME_MS) },
      }).catch(() => false);
      setCopied((before) => before || done);
      setMessage(done ? COPIED : NOT_COPIED);
    }
  }, [token]);

  const forget = useCallback(() => {
    setToken(null);
    setCopied(false);
    setMessage(null);
  }, []);

  const reset = useCallback(() => setFailure(null), []);

  return { step, status, unavailable, message, failure, working, token, copied, retry, create, revoke, copy, forget, reset };
}

/** After a 5xx or a cut answer the token may exist, but nobody will see it. */
function notCreated(result: ApiResult<unknown>): Message {
  if (result.kind !== 'error') {
    return UNKNOWN;
  }
  if (result.status === 403) {
    return EXPIRED;
  }
  return result.status >= 500 ? UNKNOWN : NOT_CREATED;
}
