import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import {
  deleteTransaction,
  getTransaction,
  listCreditAccounts,
  moveTransaction,
  removeInstallmentPlan,
  setInstallmentPlan,
  updateTransaction,
  type CreditAccountList,
  type InstallmentMonths,
  type Transaction,
  type TransactionDetail,
  type TransactionType,
} from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { dateRange } from '../ui/dates';
import { pesos } from '../ui/money';
import { announce } from '../ui/useAnnouncement';
import { useWhileFocused } from '../ui/useWhileFocused';
import { canHavePlan, type PlanChoice } from './InstallmentsCard';
import {
  MERCHANT_NOT_ALLOWED,
  REFUND_PROBLEMS,
  formOf,
  nounOf,
  validate,
  valuesOf,
  type PurchaseErrors,
  type PurchaseForm,
  type Values,
} from './purchaseForm';

type State =
  | { name: 'connecting' }
  | { name: 'failed'; reason: 'offline' | 'unavailable' }
  | { name: 'ready'; detail: TransactionDetail; accounts: CreditAccountList }
  /** Another device deleted it. */
  | { name: 'gone' };

const SAVED = 'Tu cambio se guardó.';
const changed = (noun: string) =>
  `Esta ${noun} cambió en otro dispositivo. Te mostramos los datos actuales; tu cambio no se guardó.`;
const notDeleted = (noun: string) =>
  `Esta ${noun} cambió en otro dispositivo. Te mostramos los datos actuales; no se borró.`;
/** The first attempt arrived, but the person changed something before trying again. */
const EARLIER_SAVED =
  'Tu intento anterior sí se guardó, pero este no. Revisa los datos actuales y vuelve a hacer el cambio.';
const NOT_CHECKED = 'No pudimos comprobar si tu cambio se guardó. Inténtalo de nuevo: no se duplicará.';
const UNCERTAIN = 'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const UNCERTAIN_DELETION = 'El servidor no respondió, así que no sabemos si se borró. Inténtalo de nuevo.';
const NOT_SAVED = 'El servidor no pudo guardar el cambio. Inténtalo de nuevo en unos minutos.';
const deletionFailed = (noun: string) => `El servidor no pudo borrar la ${noun}. Inténtalo de nuevo en unos minutos.`;
const notDeletedOrLoaded = (noun: string) =>
  `Esta ${noun} cambió en otro dispositivo y no se borró. No pudimos cargar los datos actuales. Inténtalo de nuevo.`;
const UNKNOWN = 'Esa cuenta o tarjeta ya no existe. Elige otra.';
const HAS_REFUNDS = 'Esta compra tiene devoluciones. Bórralas antes de borrarla o cambiarla de cuenta.';

const PROBLEMS: Record<string, string> = {
  '/problems/daily-edit-limit-reached': 'Ya hiciste 15 ediciones hoy, que es el máximo. Continúa mañana.',
  '/problems/transaction-date-out-of-range': 'Esa fecha no se puede usar en esta cuenta. Elige otra.',
  '/problems/account-archived': 'Esa cuenta está archivada. Elige otra o restáurala en Tarjetas.',
  '/problems/purchase-has-refunds': HAS_REFUNDS,
  '/problems/installments-too-small':
    'Con ese monto, una mensualidad quedaría en menos de un centavo. Cambia primero el plazo.',
  ...REFUND_PROBLEMS,
};
const UNCERTAIN_MOVE = 'El servidor no respondió, así que no sabemos si cambió de corte. Inténtalo de nuevo.';
const notMoved = (noun: string) =>
  `Esta ${noun} cambió en otro dispositivo. Te mostramos los datos actuales; no cambió de corte.`;
const NOT_MOVED = 'No pudimos cambiarla de corte. Inténtalo de nuevo en unos minutos.';
const notNear = (noun: string) =>
  `Esta ${noun} ya no se puede mover: su corte no está confirmado o no es de sus últimos días.`;
const UNCERTAIN_PLAN =
  'El servidor no respondió, así que no sabemos si se guardaron los meses. Inténtalo de nuevo.';
/** It is not another device who changed it. */
const CANCELLED_BY_BANK = 'Tu banco canceló esta compra; tu cambio no se guardó.';
const NOT_DELETED_CANCELLED = 'Tu banco canceló esta compra; todavía no se borró.';
const PLAN_CHANGED =
  'Esta compra cambió en otro dispositivo. Te mostramos los datos actuales; los meses no se guardaron.';
/** For VoiceOver: the buttons that were there disappear. */
const PLAN_DISCARDED = 'Cambio descartado.';
const PLAN_NOT_SAVED = 'No pudimos guardar los meses. Inténtalo de nuevo en unos minutos.';

function planSaved({ transaction, period, installmentOptions }: TransactionDetail): string {
  const plan = installmentOptions?.find(({ months }) => months === transaction.installments);
  return plan
    ? `La compra quedó a ${plan.months} meses: ${pesos(plan.amount)} por corte.`
    : `La compra volvió a pago único. Cuenta completa en el corte del ${dateRange(period.start, period.cutoff)}.`;
}

const isCancelled = ({ transaction }: TransactionDetail): boolean => transaction.status === 'CANCELLED';

const monthsOf = ({ transaction }: TransactionDetail): InstallmentMonths | null => transaction.installments ?? null;

const isSame = (transaction: Transaction, values: Values): boolean =>
  transaction.accountId === values.accountId &&
  transaction.cardId === values.cardId &&
  transaction.amount === values.amount &&
  transaction.merchant === values.merchant &&
  transaction.date === values.date &&
  // The one of a linked refund is of its purchase, so nobody edits it.
  (transaction.purchaseId !== undefined || transaction.category === values.category);

/** Loads one purchase or refund, and sends its changes one at a time. `onDeleted` runs once the server confirms it. */
export function usePurchase({ client }: Session, id: string, onDeleted: (type: TransactionType) => void) {
  const [state, setState] = useState<State>({ name: 'connecting' });
  /** Null while the person only looks at it. */
  const [form, setForm] = useState<PurchaseForm | null>(null);
  const [errors, setErrors] = useState<PurchaseErrors>({});
  const [message, setMessage] = useState<Message | null>(null);
  const [working, setWorking] = useState<'saving' | 'deleting' | 'moving' | 'spreading' | null>(null);
  const busy = useRef(false);
  /** The attempts without an answer, which may have arrived. */
  const unanswered = useRef<Values[]>([]);
  /** Whether what this phone shows may be older than what was saved. */
  const [uncertain, setUncertain] = useState(false);
  /** Whether the last load failed, so what this phone shows may be old. */
  const [outdated, setOutdated] = useState(false);
  /** The months that are not saved, and the version of the purchase that the person saw while choosing them. */
  const [chosenPlan, setChosenPlan] = useState<(PlanChoice & { version: number }) | null>(null);
  const latestPlan = useRef(chosenPlan);
  const changePlan = useCallback((next: typeof chosenPlan) => {
    latestPlan.current = next;
    setChosenPlan(next);
  }, []);
  /** The terms sent without an answer since the last load. They may have been saved. */
  const [unansweredPlans, setUnansweredPlans] = useState<(InstallmentMonths | null)[]>([]);

  /** How many changes the server confirmed, to ignore what was read before them. */
  const confirmed = useRef(0);
  const show = useCallback((detail: TransactionDetail) => {
    confirmed.current++;
    setState((current) => (current.name === 'ready' ? { ...current, detail } : current));
  }, []);

  /** Returns the purchase, undefined if it is gone, or null if the server did not say. */
  const load = useCallback(async (): Promise<TransactionDetail | undefined | null> => {
    const before = confirmed.current;
    const [detail, accounts] = await Promise.all([
      callApi((signal) => getTransaction({ client, path: { transactionId: id }, signal }), SESSION_TIMEOUT_MS),
      callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS),
    ]);
    if (before !== confirmed.current) {
      return null;
    }
    if (detail.kind === 'error' && detail.status === 404) {
      setState({ name: 'gone' });
      return undefined;
    }
    if (detail.kind !== 'ok' || accounts.kind !== 'ok') {
      const reason = [detail, accounts].some(({ kind }) => kind === 'no-answer') ? 'offline' : 'unavailable';
      setState((current) => (current.name === 'ready' ? current : { name: 'failed', reason }));
      setOutdated(true);
      return null;
    }
    setState({ name: 'ready', detail: detail.data, accounts: accounts.data });
    setOutdated(false);
    setUnansweredPlans([]);
    // The screen shows again what is saved.
    setMessage((current) => (current?.text === UNCERTAIN_PLAN ? null : current));
    const plan = latestPlan.current;
    if (plan && (plan.version !== detail.data.transaction.version || !canHavePlan(detail.data))) {
      // Saving it now would overwrite what another phone just changed.
      changePlan(null);
      if (monthsOf(detail.data) !== plan.months) {
        setMessage({ text: isCancelled(detail.data) ? CANCELLED_BY_BANK : PLAN_CHANGED, failed: true });
      }
    }
    if (detail.data.refunds.length === 0) {
      // The person has just deleted them.
      setMessage((current) => (current?.text === HAS_REFUNDS ? null : current));
    }
    return detail.data;
  }, [changePlan, client, id]);

  useWhileFocused(
    useCallback(() => {
      void load();
    }, [load]),
  );

  const retry = useCallback(() => {
    setState({ name: 'connecting' });
    void load();
  }, [load]);

  const change = useCallback((changes: Partial<PurchaseForm>) => {
    setErrors((current) => ({
      amount: 'amount' in changes ? undefined : current.amount,
      merchant: 'merchant' in changes ? undefined : current.merchant,
    }));
    setMessage(null);
    setForm((current) => current && { ...current, ...changes });
  }, []);

  const transaction = state.name === 'ready' ? state.detail.transaction : null;
  const noun = nounOf(transaction?.type ?? 'PURCHASE');

  const edit = useCallback(() => {
    if (transaction) {
      setErrors({});
      setMessage(null);
      setForm(formOf(transaction));
    }
  }, [transaction]);

  const stopEditing = useCallback(() => {
    setMessage(null);
    setForm(null);
    if (unanswered.current.length > 0) {
      // Only the server knows which values it has.
      unanswered.current = [];
      setUncertain(false);
      retry();
    }
  }, [retry]);

  const saved = useCallback(
    (detail: TransactionDetail) => {
      const { accountId, periodNumber } = detail.transaction;
      const moved = transaction?.accountId !== accountId || transaction.periodNumber !== periodNumber;
      const { start, cutoff } = detail.period;
      unanswered.current = [];
      setUncertain(false);
      setForm(null);
      if (transaction?.movedByHand && !detail.transaction.movedByHand) {
        setMessage({ text: `${SAVED} La ${noun} volvió al corte que le toca por su fecha: ${dateRange(start, cutoff)}.` });
        return;
      }
      setMessage({
        text: moved ? `${SAVED} La ${noun} ahora cuenta en el corte del ${dateRange(start, cutoff)}.` : SAVED,
      });
    },
    [noun, transaction],
  );

  const save = useCallback(
    async (payment: string, date: string) => {
      if (busy.current || !form || !transaction) {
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
      const values = valuesOf(form, payment, date);
      if (isSame(transaction, values) && unanswered.current.length === 0) {
        stopEditing();
        return;
      }
      busy.current = true;
      setWorking('saving');
      setMessage(null);
      const { version } = transaction;
      const result = await callApi(
        (signal) =>
          updateTransaction({ client, path: { transactionId: id }, body: { version, ...values }, signal }),
        SESSION_TIMEOUT_MS,
      );
      const type = result.kind === 'error' ? (result.type ?? '') : '';
      if (result.kind === 'ok') {
        show(result.data);
        saved(result.data);
      } else if (result.kind === 'no-answer' || result.status >= 500) {
        // Render may answer a 502 or a 504 for a change that was saved.
        unanswered.current.push(values);
        setUncertain(true);
        setMessage({ text: UNCERTAIN, failed: true });
      } else if (type === '/problems/transaction-changed') {
        const current = await load();
        if (current === null) {
          setMessage({ text: NOT_CHECKED, failed: true });
        } else if (current && isCancelled(current)) {
          unanswered.current = [];
          setUncertain(false);
          setForm(null);
          setMessage({ text: CANCELLED_BY_BANK, failed: true });
        } else if (current && isSame(current.transaction, values)) {
          // It was the one of this phone, whose answer was lost.
          saved(current);
        } else if (current) {
          const earlier = unanswered.current.some((attempt) => isSame(current.transaction, attempt));
          unanswered.current = [];
          setUncertain(false);
          setForm(formOf(current.transaction));
          setMessage({ text: earlier ? EARLIER_SAVED : changed(noun), failed: true });
        }
      } else if (type === '/problems/merchant-not-allowed') {
        setErrors({ merchant: MERCHANT_NOT_ALLOWED });
        setMessage({ text: MERCHANT_NOT_ALLOWED, failed: true });
      } else {
        setMessage({ text: result.status === 404 ? UNKNOWN : (PROBLEMS[type] ?? NOT_SAVED), failed: true });
        if (result.status === 404 || result.status === 409) {
          // The purchase or the accounts are not as this phone thought.
          const current = await load();
          if (current && current.transaction.version !== version) {
            // Saving again would overwrite what another phone just changed.
            unanswered.current = [];
            setUncertain(false);
            setForm(formOf(current.transaction));
            setMessage({ text: isCancelled(current) ? CANCELLED_BY_BANK : changed(noun), failed: true });
          }
        }
      }
      busy.current = false;
      setWorking(null);
    },
    [client, form, id, load, message, noun, saved, show, stopEditing, transaction],
  );

  /** To the next period, or back to the one of its date. */
  const move = useCallback(
    async (moved: boolean) => {
      if (busy.current || !transaction) {
        return;
      }
      busy.current = true;
      setWorking('moving');
      setMessage(null);
      const { version } = transaction;
      const result = await callApi(
        (signal) => moveTransaction({ client, path: { transactionId: id }, body: { version, moved }, signal }),
        SESSION_TIMEOUT_MS,
      );
      const done = ({ period }: TransactionDetail) =>
        setMessage({ text: `La ${noun} ahora cuenta en el corte del ${dateRange(period.start, period.cutoff)}.` });
      if (result.kind === 'ok') {
        show(result.data);
        done(result.data);
      } else if (result.kind === 'no-answer' || result.status >= 500) {
        setMessage({ text: UNCERTAIN_MOVE, failed: true });
      } else {
        const current = await load();
        if (current && isCancelled(current)) {
          setMessage({ text: CANCELLED_BY_BANK, failed: true });
        } else if (current?.transaction.movedByHand === moved) {
          // It was the one of this phone, whose answer was lost, or another one asked for the same.
          done(current);
        } else if (current !== undefined) {
          const text =
            result.type === '/problems/not-near-confirmed-cutoff'
              ? notNear(noun)
              : result.type !== '/problems/transaction-changed'
                ? NOT_MOVED
                : current === null
                  ? NOT_CHECKED
                  : notMoved(noun);
          setMessage({ text, failed: true });
        }
      }
      busy.current = false;
      setWorking(null);
    },
    [client, id, load, noun, show, transaction],
  );

  const choosePlan = useCallback(
    (next: PlanChoice) => {
      if (!transaction) {
        return;
      }
      if (unansweredPlans.length > 0) {
        // Even with what this phone shows as saved, the server may have something else.
        changePlan({ ...next, version: transaction.version });
        return;
      }
      setMessage(null);
      const saved = transaction.installments ?? null;
      if (next.on === (saved !== null) && next.months === saved) {
        changePlan(null);
        announce(PLAN_DISCARDED);
      } else {
        changePlan({ ...next, version: transaction.version });
      }
    },
    [changePlan, transaction, unansweredPlans],
  );

  const cancelPlan = useCallback(() => {
    setMessage(null);
    changePlan(null);
    announce(PLAN_DISCARDED);
    if (unansweredPlans.length > 0) {
      // Only the server knows which term it has.
      retry();
    }
  }, [changePlan, retry, unansweredPlans]);

  /** Over those months, or null to take it back to a single payment. */
  const spread = useCallback(
    async (months: InstallmentMonths | null) => {
      if (busy.current || !transaction) {
        return;
      }
      busy.current = true;
      setWorking('spreading');
      setMessage(null);
      const { version } = transaction;
      const path = { transactionId: id };
      const result = await callApi(
        (signal) =>
          months === null
            ? removeInstallmentPlan({ client, path, query: { version }, signal })
            : setInstallmentPlan({ client, path, body: { version, months }, signal }),
        SESSION_TIMEOUT_MS,
      );
      const done = (detail: TransactionDetail) => {
        changePlan(null);
        setUnansweredPlans([]);
        setMessage({ text: planSaved(detail) });
      };
      if (result.kind === 'ok') {
        show(result.data);
        done(result.data);
      } else if (result.kind === 'no-answer' || result.status >= 500) {
        setUnansweredPlans((current) => [...current, months]);
        setMessage({ text: UNCERTAIN_PLAN, failed: true });
      } else {
        const current = await load();
        if (current && isCancelled(current)) {
          changePlan(null);
          setMessage({ text: CANCELLED_BY_BANK, failed: true });
        } else if (current && monthsOf(current) === months) {
          // It was the one of this phone, whose answer was lost, or another one asked for the same.
          done(current);
        } else if (current === null) {
          setMessage({ text: NOT_CHECKED, failed: true });
        } else if (current && current.transaction.version !== version) {
          const earlier = unansweredPlans.includes(monthsOf(current));
          setMessage({ text: earlier ? EARLIER_SAVED : PLAN_CHANGED, failed: true });
        } else if (current) {
          setMessage({ text: PLAN_NOT_SAVED, failed: true });
        }
      }
      busy.current = false;
      setWorking(null);
    },
    [changePlan, client, id, load, show, transaction, unansweredPlans],
  );

  const remove = useCallback(async () => {
    if (busy.current || !transaction) {
      return;
    }
    busy.current = true;
    setWorking('deleting');
    setMessage(null);
    const { version } = transaction;
    const result = await callApi(
      // The answer has no body.
      async (signal) => {
        const answer = await deleteTransaction({
          client,
          path: { transactionId: id },
          query: { version },
          signal,
        });
        return { ...answer, data: true };
      },
      SESSION_TIMEOUT_MS,
    );
    busy.current = false;
    setWorking(null);
    if (result.kind === 'ok' || (result.kind === 'error' && result.status === 404)) {
      onDeleted(transaction.type);
    } else if (result.kind === 'no-answer' || result.status >= 500) {
      setMessage({ text: UNCERTAIN_DELETION, failed: true });
    } else if (result.type === '/problems/transaction-changed') {
      const current = await load();
      if (current !== undefined) {
        const text = current && isCancelled(current) ? NOT_DELETED_CANCELLED : (current ? notDeleted : notDeletedOrLoaded)(noun);
        setMessage({ text, failed: true });
      }
    } else if (result.type === '/problems/purchase-has-refunds') {
      // Recorded from another phone.
      setMessage({ text: HAS_REFUNDS, failed: true });
      void load();
    } else {
      setMessage({ text: deletionFailed(noun), failed: true });
    }
  }, [client, id, load, noun, onDeleted, transaction]);

  /** Instead of asking to confirm what the server would reject. */
  const refuseDeletion = useCallback(() => {
    setMessage({ text: HAS_REFUNDS, failed: true });
    if (message?.text === HAS_REFUNDS) {
      announce(HAS_REFUNDS);
    }
    // Another phone may have deleted them.
    void load();
  }, [load, message]);

  return {
    state,
    form,
    errors,
    message,
    working,
    uncertain,
    outdated,
    retry,
    reload: load,
    edit,
    change,
    stopEditing,
    save,
    move,
    planDraft: chosenPlan,
    planUncertain: unansweredPlans.length > 0,
    choosePlan,
    cancelPlan,
    spread,
    remove,
    refuseDeletion,
  };
}
