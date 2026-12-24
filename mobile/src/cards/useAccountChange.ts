import { useFocusEffect } from 'expo-router';
import { useCallback, useRef, useState } from 'react';

import { callApi, type ApiResult } from '../api/callApi';
import { listCreditAccounts, type CreditAccount } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { ALIAS_NOT_ALLOWED } from './accountForm';

type State =
  | { name: 'connecting' }
  | { name: 'failed'; reason: 'offline' | 'unavailable' }
  | { name: 'ready'; account: CreditAccount }
  /** Another device deleted it. */
  | { name: 'gone' };

export interface Change {
  send: (signal: AbortSignal) => Promise<{ data?: unknown; error?: unknown; response?: Response }>;
  /** Whether the account is already as the person asked. Undefined if it no longer exists. */
  isDone: (account: CreditAccount | undefined) => boolean;
}

export const CHANGED =
  'Esta cuenta cambió en otro dispositivo. Te mostramos los datos actuales; tu cambio no se guardó.';

const PROBLEMS: Record<string, string> = {
  '/problems/account-changed': CHANGED,
  '/problems/has-transactions':
    'Ya tiene movimientos, así que conserva su historial. En lugar de eliminarla, archívala o desactívala.',
  '/problems/card-ending-taken': 'Esta cuenta ya tiene una tarjeta con esa terminación.',
  '/problems/card-limit-reached': 'Esta cuenta ya tiene 20 tarjetas, que es el máximo. Elimina una sin movimientos.',
  '/problems/last-active-card': 'Es la única tarjeta activa. Reemplázala o archiva la cuenta.',
  '/problems/alias-not-allowed': ALIAS_NOT_ALLOWED,
};

const NO_ANSWER = 'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const NOT_SAVED = 'El servidor no pudo guardar el cambio. Inténtalo de nuevo en unos minutos.';

/** Loads one account, and sends its changes one at a time. `onSaved` runs once the server confirms one. */
export function useAccountChange(session: Session, accountId: string, onSaved: (text: string) => void) {
  const { client } = session;
  const [state, setState] = useState<State>({ name: 'connecting' });
  const [message, setMessage] = useState<Message | null>(null);
  const [saving, setSaving] = useState(false);
  const busy = useRef(false);

  /** Returns the current account, or null if the server did not say. */
  const load = useCallback(async (): Promise<{ account: CreditAccount | undefined } | null> => {
    const result = await callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS);
    if (result.kind !== 'ok') {
      setState({ name: 'failed', reason: result.kind === 'no-answer' ? 'offline' : 'unavailable' });
      return null;
    }
    const account = result.data.accounts.find(({ id }) => id === accountId);
    setState(account ? { name: 'ready', account } : { name: 'gone' });
    return { account };
  }, [accountId, client]);

  useFocusEffect(
    useCallback(() => {
      void load();
    }, [load]),
  );

  const retry = useCallback(() => {
    setState({ name: 'connecting' });
    void load();
  }, [load]);

  const change = useCallback(
    async ({ send, isDone }: Change, savedText: string) => {
      if (busy.current) {
        return;
      }
      busy.current = true;
      setSaving(true);
      setMessage(null);
      const result: ApiResult<unknown> = await callApi(send, SESSION_TIMEOUT_MS);
      let done = result.kind === 'ok';
      if (result.kind === 'no-answer') {
        setMessage({ text: NO_ANSWER, failed: true });
      } else if (result.kind === 'error') {
        const type = result.type ?? '';
        const outdated = result.status === 404 || type === '/problems/account-changed';
        if (outdated || type === '/problems/has-transactions') {
          // The change may be the one of this phone, whose answer was lost.
          const current = await load();
          done = outdated && current !== null && isDone(current.account);
        }
        if (!done) {
          setMessage({ text: result.status === 404 ? CHANGED : (PROBLEMS[type] ?? NOT_SAVED), failed: true });
        }
      }
      busy.current = false;
      setSaving(false);
      if (done) {
        onSaved(savedText);
      }
    },
    [load, onSaved],
  );

  return { state, message, setMessage, saving, change, retry };
}
