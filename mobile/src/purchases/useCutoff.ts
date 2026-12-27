import { useCallback, useRef, useState } from 'react';

import { callApi } from '../api/callApi';
import {
  confirmCutoff,
  listCreditAccounts,
  listTransactions,
  removeConfirmedCutoff,
  type CreditAccount,
  type CutoffChange,
  type TransactionPeriod,
} from '../api/generated';
import { SESSION_TIMEOUT_MS, type Session } from '../session/session';
import type { Message } from '../ui/Banner';
import { useWhileFocused } from '../ui/useWhileFocused';

interface Loaded {
  account: CreditAccount;
  period: TransactionPeriod;
  today: string;
}

type State =
  | { name: 'connecting' }
  | { name: 'failed'; reason: 'offline' | 'unavailable' }
  | ({ name: 'ready' } & Loaded)
  /** Another device deleted the account, or the period does not exist yet. */
  | { name: 'gone' }
  /** Without the change if its answer was lost. */
  | { name: 'done'; period: TransactionPeriod; change: CutoffChange | null };

const CHANGED = 'Esta cuenta cambió en otro dispositivo. Te mostramos los datos actuales; tu cambio no se guardó.';
const OUT_OF_RANGE = 'Este corte no puede terminar ese día: se cruza con otro corte. Revisa la fecha.';
const NO_ESTIMATE = 'No se puede volver a la fecha estimada: se cruza con otro corte confirmado.';
const STILL_OPEN = 'Este corte sigue abierto. Podrás confirmarlo cuando termine.';
const MOVED_LATER =
  'Moviste movimientos a un corte que, con este cambio, aún no empezaría. Búscalos en Movimientos, donde dice «Movida a mano», y regrésalos al corte de su fecha.';
/** The first attempt arrived, but the person chose another day before trying again. */
const EARLIER_SAVED =
  'Tu intento anterior sí se guardó, pero este no. Revisa la fecha actual y vuelve a hacer el cambio.';
const UNCERTAIN = 'El servidor no respondió, así que no sabemos si se guardó. Inténtalo de nuevo: no se duplicará.';
const NOT_CHECKED = 'No pudimos comprobar si tu cambio se guardó. Inténtalo de nuevo: no se duplicará.';
const NOT_SAVED = 'El servidor no pudo guardar el cambio. Inténtalo de nuevo en unos minutos.';

/** Whether the period already ends as the person asked. Null asks for the estimated cutoff. */
const isDone = ({ confirmed, cutoff }: TransactionPeriod, wanted: string | null) =>
  wanted === null ? !confirmed : confirmed && cutoff === wanted;

/** Loads one period of an account and changes its cutoff. */
export function useCutoff({ client }: Session, accountId: string, period: number) {
  const [state, setState] = useState<State>({ name: 'connecting' });
  const [message, setMessage] = useState<Message | null>(null);
  const [saving, setSaving] = useState(false);
  const busy = useRef(false);
  /** Null while the person has not touched the calendar. */
  const [chosen, setChosen] = useState<string | null>(null);
  /** What the attempts without an answer asked for, because any of them may have been saved. */
  const unanswered = useRef<(string | null)[]>([]);
  const [uncertain, setUncertain] = useState(false);

  /** Returns undefined if it is gone, or null if the server did not say. What was loaded stays then. */
  const load = useCallback(async (): Promise<Loaded | undefined | null> => {
    const [list, accounts] = await Promise.all([
      callApi((signal) => listTransactions({ client, query: { accountId, period }, signal }), SESSION_TIMEOUT_MS),
      callApi((signal) => listCreditAccounts({ client, signal }), SESSION_TIMEOUT_MS),
    ]);
    if (list.kind === 'error' && list.status === 404) {
      setState({ name: 'gone' });
      return undefined;
    }
    if (list.kind !== 'ok' || accounts.kind !== 'ok') {
      const reason = [list, accounts].some(({ kind }) => kind === 'no-answer') ? 'offline' : 'unavailable';
      setState((current) => (current.name === 'ready' ? current : { name: 'failed', reason }));
      return null;
    }
    const account = accounts.data.accounts.find(({ id }) => id === accountId);
    if (!account) {
      setState({ name: 'gone' });
      return undefined;
    }
    const loaded = { account, period: list.data.period, today: list.data.today };
    setState({ name: 'ready', ...loaded });
    return loaded;
  }, [accountId, client, period]);

  useWhileFocused(
    useCallback(() => {
      void load();
    }, [load]),
  );

  const retry = useCallback(() => {
    setState({ name: 'connecting' });
    void load();
  }, [load]);

  /** @param cutoff null to go back to the estimated one */
  const save = async (cutoff: string | null) => {
    if (busy.current || state.name !== 'ready') {
      return;
    }
    busy.current = true;
    setSaving(true);
    setMessage(null);
    const { version } = state.account;
    const path = { accountId, period };
    const result = await callApi(
      (signal) =>
        cutoff === null
          ? removeConfirmedCutoff({ client, path, query: { version }, signal })
          : confirmCutoff({ client, path, body: { version, cutoff }, signal }),
      SESSION_TIMEOUT_MS,
    );
    if (result.kind === 'ok') {
      setState({ name: 'done', period: result.data.period, change: result.data });
    } else if (result.kind === 'no-answer' || result.status >= 500) {
      // Render may answer a 502 or a 504 for a change that was saved.
      unanswered.current.push(cutoff);
      setUncertain(true);
      setMessage({ text: UNCERTAIN, failed: true });
    } else if (result.status === 404 || result.type === '/problems/account-changed') {
      const current = await load();
      if (current === null) {
        setMessage({ text: NOT_CHECKED, failed: true });
      } else if (current && unanswered.current.includes(cutoff) && isDone(current.period, cutoff)) {
        // It was the one of this phone, whose answer was lost.
        setState({ name: 'done', period: current.period, change: null });
      } else if (current) {
        const earlier = unanswered.current.some((wanted) => isDone(current.period, wanted));
        unanswered.current = [];
        setUncertain(false);
        // The calendar shows the current day: saving again would overwrite it.
        setChosen(null);
        setMessage({ text: earlier ? EARLIER_SAVED : CHANGED, failed: true });
      }
    } else {
      const problems: Record<string, string> = {
        '/problems/cutoff-out-of-range': cutoff === null ? NO_ESTIMATE : OUT_OF_RANGE,
        '/problems/period-open': STILL_OPEN,
        '/problems/moved-to-future-period': MOVED_LATER,
      };
      setMessage({ text: problems[result.type ?? ''] ?? NOT_SAVED, failed: true });
    }
    busy.current = false;
    setSaving(false);
  };

  const choose = useCallback((date: string) => {
    setMessage(null);
    setChosen(date);
  }, []);

  return { state, message, chosen, choose, saving, uncertain, retry, save };
}
