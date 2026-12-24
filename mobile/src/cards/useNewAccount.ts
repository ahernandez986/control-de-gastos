import * as Crypto from 'expo-crypto';
import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import { createCreditAccount, previewCreditAccount, type CreditAccountPreview } from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import {
  ALIAS_NOT_ALLOWED,
  EMPTY_FORM,
  remainingErrors,
  toRequest,
  validate,
  type AccountForm,
  type FormErrors,
} from './accountForm';

type Step =
  | { name: 'form' }
  | { name: 'connecting' }
  | { name: 'failed'; reason: 'offline' | 'unavailable' }
  | { name: 'start'; preview: CreditAccountPreview }
  /** An earlier attempt did arrive, with other data. */
  | { name: 'alreadyCreated' };

const NOT_SAVED = {
  'no-answer':
    'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.',
  error: 'El servidor no pudo guardar la cuenta. Inténtalo de nuevo en unos minutos.',
  limit: 'Ya tienes 10 cuentas, que es el máximo.',
  date: 'Las fechas cambiaron desde que empezaste. Elige de nuevo desde cuándo cuenta.',
};

/** `onSaved` runs once, when the server confirms the account. */
export function useNewAccount({ client }: Session, onSaved: () => void) {
  const [form, setForm] = useState<AccountForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FormErrors>({});
  const [step, setStep] = useState<Step>({ name: 'form' });
  const [message, setMessage] = useState<Message | null>(null);
  const [saving, setSaving] = useState(false);
  /** The same for every attempt, so that a retry does not create another account. */
  const [requestId] = useState(() => Crypto.randomUUID());
  const busy = useRef(false);
  /** So that the answer to a cancelled question changes nothing. */
  const question = useRef(0);

  const change = useCallback(
    (next: AccountForm) => {
      setErrors(remainingErrors(errors, form, next));
      setMessage(null);
      setForm(next);
    },
    [errors, form],
  );

  const preview = useCallback(async () => {
    setStep({ name: 'connecting' });
    const current = ++question.current;
    const { bank, cutoffDay, paymentDays } = form;
    const body = { bank, cutoffDay: Number(cutoffDay), paymentDays: Number(paymentDays) };
    const result = await callApi((signal) => previewCreditAccount({ client, body, signal }), SESSION_TIMEOUT_MS);
    if (current !== question.current) {
      return;
    }
    setStep(
      result.kind === 'ok'
        ? { name: 'start', preview: result.data }
        : { name: 'failed', reason: result.kind === 'no-answer' ? 'offline' : 'unavailable' },
    );
  }, [client, form]);

  const next = useCallback(() => {
    const found = validate(form);
    setErrors(found);
    const first = Object.values(found)[0];
    // The field may be out of view.
    setMessage(first ? { text: `Revisa los datos marcados. ${first}`, failed: true } : null);
    if (!first) {
      void preview();
    }
  }, [form, preview]);

  const backToForm = useCallback(() => {
    question.current++;
    setMessage(null);
    setStep({ name: 'form' });
  }, []);

  const save = useCallback(
    async (startsOn: string) => {
      if (busy.current) {
        return;
      }
      busy.current = true;
      setSaving(true);
      setMessage(null);
      const body = toRequest(form, requestId, startsOn);
      const result = await callApi((signal) => createCreditAccount({ client, body, signal }), SESSION_TIMEOUT_MS);
      busy.current = false;
      setSaving(false);
      if (result.kind === 'ok') {
        onSaved();
      } else if (result.kind === 'no-answer') {
        setMessage({ text: NOT_SAVED['no-answer'], failed: true });
      } else if (result.type === '/problems/account-already-created') {
        setStep({ name: 'alreadyCreated' });
      } else if (result.type === '/problems/alias-not-allowed') {
        setErrors({ alias: ALIAS_NOT_ALLOWED });
        setMessage({ text: ALIAS_NOT_ALLOWED, failed: true });
        setStep({ name: 'form' });
      } else if (result.type === '/problems/start-date-out-of-range') {
        await preview();
        setMessage({ text: NOT_SAVED.date });
      } else {
        const limit = result.type === '/problems/account-limit-reached';
        setMessage({ text: limit ? NOT_SAVED.limit : NOT_SAVED.error, failed: true });
      }
    },
    [client, form, onSaved, preview, requestId],
  );

  return { form, change, errors, step, message, saving, next, retry: preview, backToForm, save };
}
