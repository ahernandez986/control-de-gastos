import * as Crypto from 'expo-crypto';
import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { createTransaction, type NewTransaction, type Transaction } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { announce } from '../ui/useAnnouncement';
import {
  EMPTY_PURCHASE,
  MERCHANT_NOT_ALLOWED,
  toRequest,
  validate,
  type PurchaseErrors,
  type PurchaseForm,
} from './purchaseForm';

const NO_ANSWER = 'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const FAILED = 'El servidor falló, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const NOT_SAVED = 'El servidor no pudo guardar la compra. Inténtalo de nuevo en unos minutos.';
const UNKNOWN = 'Esa cuenta o tarjeta ya no existe. Elige otra.';

const PROBLEMS: Record<string, string> = {
  '/problems/daily-limit-reached': 'Ya registraste 200 compras hoy, que es el máximo. Continúa mañana.',
  '/problems/transaction-date-out-of-range': 'Esa fecha no se puede usar en esta cuenta. Elige otra.',
  '/problems/account-archived': 'Esa cuenta está archivada. Elige otra o restáurala en Tarjetas.',
};

interface Callbacks {
  /** Runs once, when the server confirms the purchase. */
  onSaved: (purchase: Transaction) => void;
  /** The accounts are not as this phone thought. */
  onOutdated: () => void;
}

export function useNewPurchase({ client }: Session, { onSaved, onOutdated }: Callbacks) {
  const [form, setForm] = useState<PurchaseForm>(EMPTY_PURCHASE);
  const [errors, setErrors] = useState<PurchaseErrors>({});
  const [message, setMessage] = useState<Message | null>(null);
  const [saving, setSaving] = useState(false);
  /** What an earlier attempt recorded, or null if it is not certain which one. Undefined if none did. */
  const [recorded, setRecorded] = useState<NewTransaction | null | undefined>();
  /** The same for every attempt, so that a retry does not record another purchase. */
  const [requestId] = useState(() => Crypto.randomUUID());
  const busy = useRef(false);
  /** Whether leaving and writing it again could record it twice. */
  const [uncertain, setUncertain] = useState(false);
  /** The attempts that may have arrived. */
  const unanswered = useRef<NewTransaction[]>([]);

  const change = useCallback((changes: Partial<PurchaseForm>) => {
    setErrors((current) => ({
      amount: 'amount' in changes ? undefined : current.amount,
      merchant: 'merchant' in changes ? undefined : current.merchant,
    }));
    setMessage(null);
    setForm((current) => ({ ...current, ...changes }));
  }, []);

  const save = useCallback(
    async (payment: string, date: string) => {
      if (busy.current) {
        return;
      }
      const found = validate(form);
      setErrors(found);
      const first = found.amount ?? found.merchant;
      if (first) {
        // The field may be out of view.
        const text = `Revisa los datos marcados. ${first}`;
        setMessage({ text, failed: true });
        if (message?.text === text) {
          // The same text does not change, so nobody would hear it again.
          announce(text);
        }
        return;
      }
      busy.current = true;
      setSaving(true);
      setMessage(null);
      // A retry sends the same, also after midnight or a purchase from another phone.
      setForm((current) => ({ ...current, payment, date }));
      const body = toRequest(form, payment, date, requestId);
      const result = await callApi((signal) => createTransaction({ client, body, signal }), SESSION_TIMEOUT_MS);
      busy.current = false;
      setSaving(false);
      if (result.kind === 'ok') {
        onSaved(result.data);
        return;
      }
      const type = result.kind === 'error' ? (result.type ?? '') : '';
      // Render may answer a 502 or a 504 for a purchase that was recorded.
      if (result.kind === 'no-answer' || result.status >= 500) {
        unanswered.current.push(body);
        setUncertain(true);
        setMessage({ text: result.kind === 'no-answer' ? NO_ANSWER : FAILED, failed: true });
      } else if (type === '/problems/transaction-already-created') {
        const attempts = new Set(unanswered.current.map((attempt) => JSON.stringify(attempt)));
        setRecorded(attempts.size === 1 ? unanswered.current[0]! : null);
      } else if (type === '/problems/merchant-not-allowed') {
        setErrors({ merchant: MERCHANT_NOT_ALLOWED });
        setMessage({ text: MERCHANT_NOT_ALLOWED, failed: true });
      } else if (result.status === 404) {
        setMessage({ text: UNKNOWN, failed: true });
        onOutdated();
      } else {
        setMessage({ text: PROBLEMS[type] ?? NOT_SAVED, failed: true });
        if (type === '/problems/account-archived' || type === '/problems/transaction-date-out-of-range') {
          onOutdated();
        }
      }
    },
    [client, form, message, onOutdated, onSaved, requestId],
  );

  return { form, change, errors, message, saving, recorded, uncertain, save };
}
