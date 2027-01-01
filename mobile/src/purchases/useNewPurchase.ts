import * as Crypto from 'expo-crypto';
import { useCallback, useRef, useState } from 'react';

import { callApi, type ApiResult } from '../api/callApi';
import {
  createTransaction,
  reviewNotification,
  type NewTransaction,
  type Transaction,
  type TransactionType,
} from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { announce } from '../ui/useAnnouncement';
import {
  EMPTY_PURCHASE,
  MERCHANT_NOT_ALLOWED,
  REFUND_PROBLEMS,
  nounOf,
  toRequest,
  validate,
  type Kind,
  type PurchaseErrors,
  type PurchaseForm,
} from './purchaseForm';

const NO_ANSWER = 'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const FAILED = 'El servidor falló, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const notSaved = (noun: string) => `El servidor no pudo guardar la ${noun}. Inténtalo de nuevo en unos minutos.`;
const UNKNOWN = 'Esa cuenta o tarjeta ya no existe. Elige otra.';
const UNKNOWN_NOTIFICATION =
  'Esa cuenta o tarjeta ya no existe, o la notificación ya no está por revisar. Elige otra tarjeta o regresa a la lista.';

export const CANCELLED_PURCHASE = 'Tu banco canceló esta compra, así que no admite devoluciones.';

const PROBLEMS: Record<string, string> = {
  '/problems/daily-limit-reached': 'Ya registraste 200 movimientos hoy, que es el máximo. Continúa mañana.',
  '/problems/demo-limit-reached': 'El demo guarda hasta 200 movimientos. Borra alguno para registrar otro.',
  '/problems/transaction-date-out-of-range': 'Esa fecha no se puede usar en esta cuenta. Elige otra.',
  '/problems/account-archived': 'Esa cuenta está archivada. Elige otra o restáurala en Tarjetas.',
  '/problems/purchase-cancelled': CANCELLED_PURCHASE,
  ...REFUND_PROBLEMS,
};

export const ALREADY_REVIEWED = '/problems/notification-already-reviewed';

/** The accounts are still as this phone knows them. */
const LIMITS = ['/problems/daily-limit-reached', '/problems/demo-limit-reached'];

/** A linked refund cannot choose another account. */
const LINKED_PROBLEMS: Record<string, string> = {
  '/problems/account-archived': 'Esta cuenta está archivada. Restáurala en Tarjetas para registrar la devolución.',
};
const PURCHASE_CHANGED = 'La compra cambió en otro dispositivo. Revisa la tarjeta e inténtalo de nuevo.';

interface Callbacks<T> {
  /** Runs once, when the server confirms it. `sent` is what the person wrote. */
  onSaved: (answer: T, sent: NewTransaction) => void;
  /** The accounts are not as this phone thought. */
  onOutdated: () => void;
}

interface Start {
  form: PurchaseForm;
  kind: Kind;
}

const NEW_PURCHASE: Start = { form: EMPTY_PURCHASE, kind: { type: 'PURCHASE' } };

/** Records a purchase or a refund. `start` is what the form has when it opens. */
export function useNewPurchase({ client }: Session, callbacks: Callbacks<Transaction>, start = NEW_PURCHASE) {
  const send = useCallback(
    (body: NewTransaction) =>
      callApi((signal) => createTransaction({ client, body, signal }), SESSION_TIMEOUT_MS),
    [client],
  );
  return useMovementForm(send, callbacks, start, UNKNOWN);
}

/** Completes a notification that waits. Its identifier, and not the one of the form, keeps it from being recorded twice. */
export function useCompletion(
  { client }: Session,
  notificationId: string,
  callbacks: Callbacks<unknown>,
  form: PurchaseForm,
  type: TransactionType,
) {
  const send = useCallback(
    ({ requestId: _, purchaseId: __, ...transaction }: NewTransaction) =>
      callApi<unknown>(
        (signal) =>
          reviewNotification({
            client,
            path: { ingestionId: notificationId },
            body: { action: 'COMPLETE', transaction },
            signal,
          }),
        SESSION_TIMEOUT_MS,
      ),
    [client, notificationId],
  );
  return useMovementForm(send, callbacks, { form, kind: { type } }, UNKNOWN_NOTIFICATION);
}

function useMovementForm<T>(
  send: (body: NewTransaction) => Promise<ApiResult<T>>,
  { onSaved, onOutdated }: Callbacks<T>,
  start: Start,
  unknown: string,
) {
  const [form, setForm] = useState<PurchaseForm>(start.form);
  const [kind, setKind] = useState<Kind>(start.kind);
  const [errors, setErrors] = useState<PurchaseErrors>({});
  const [message, setMessage] = useState<Message | null>(null);
  const [saving, setSaving] = useState(false);
  /** What an earlier attempt recorded, or null if it is not certain which one. Undefined if none did. */
  const [recorded, setRecorded] = useState<NewTransaction | null | undefined>();
  /** Someone completed or discarded the notification before. */
  const [reviewed, setReviewed] = useState(false);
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

  const changeType = useCallback((type: TransactionType) => {
    setMessage(null);
    setKind({ type });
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
      const body = toRequest(form, payment, date, requestId, kind);
      const result = await send(body);
      busy.current = false;
      setSaving(false);
      if (result.kind === 'ok') {
        onSaved(result.data, body);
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
      } else if (type === ALREADY_REVIEWED) {
        setReviewed(true);
      } else if (type === '/problems/merchant-not-allowed') {
        setErrors({ merchant: MERCHANT_NOT_ALLOWED });
        setMessage({ text: MERCHANT_NOT_ALLOWED, failed: true });
      } else if (result.status === 404) {
        setMessage({ text: unknown, failed: true });
        onOutdated();
      } else if (kind.purchaseId && result.status === 400) {
        // It is now in another account.
        setMessage({ text: PURCHASE_CHANGED, failed: true });
        onOutdated();
      } else {
        const known = (kind.purchaseId && LINKED_PROBLEMS[type]) || PROBLEMS[type];
        setMessage({ text: known ?? notSaved(nounOf(kind.type)), failed: true });
        if (result.status === 409 && !LIMITS.includes(type)) {
          onOutdated();
        }
      }
    },
    [form, kind, message, onOutdated, onSaved, requestId, send, unknown],
  );

  return { form, type: kind.type, change, changeType, errors, message, saving, recorded, reviewed, uncertain, save };
}
