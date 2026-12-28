import { act, fireEvent, screen } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, bought, openPeriod, period, rejected } from './testing/accounts';
import { ROUTES, chooseDay, chooseInAlert, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';
import { SLOW_MESSAGE } from './ui/useSlow';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const account = { ...banamex, version: 4, currentPeriod: { ...period, number: 3 } };
const LIST = `GET /api/v1/transactions?accountId=${banamex.id}`;
const CLOSED = `${LIST}&period=2`;
const PATH = `/api/v1/credit-accounts/${banamex.id}/periods/2/cutoff`;
const CONFIRM = `PUT ${PATH}`;
const REMOVE = `DELETE ${PATH}?version=4`;
const closed = { number: 2, start: '2026-11-11', cutoff: '2026-12-10', confirmed: false, open: false };
const confirmed = { ...closed, cutoff: '2026-12-09', confirmed: true };

const listed = (shown: object, transactions: object[] = []) =>
  json({ today: '2026-12-23', period: shown, spent: '0.00', count: transactions.length, total: '0.00', transactions, earlierInstallments: [] });
const changed = (changes = {}) =>
  json({ period: confirmed, changedCount: 0, changed: [], movedByHand: [], ...changes });
const show = async () => open({ pathname: '/cutoff', params: { accountId: banamex.id, period: 2 } });

// The first test also loads the whole app.
jest.setTimeout(15_000);

describe('the cutoff of a closed period', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  const server = (routes: Parameters<typeof fakeServer>[0] = {}) =>
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(account)], [CLOSED]: [listed(closed)], ...routes });

  it('opens from the closed period, saves another day and lists what changed', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to } = server({
      [LIST]: [listed({ ...openPeriod, number: 3 })],
      [CONFIRM]: [
        changed({
          changedCount: 2,
          changed: [
            { transaction: { ...bought, date: '2026-12-10', periodNumber: 3 }, previousPeriodNumber: 2 },
            {
              transaction: { ...bought, id: 'b', type: 'REFUND', merchant: 'Tienda Azul', periodNumber: 1 },
              previousPeriodNumber: 2,
            },
          ],
          movedByHand: [{ ...bought, id: 'c', merchant: 'Librería Centro', periodNumber: 3, movedByHand: true }],
        }),
      ],
    });
    await open('/transactions');
    await screen.findByText('Corte actual, fecha estimada');
    expect(screen.queryByRole('button', { name: /corte$/ })).toBeNull();
    await press('Corte anterior');
    await press('Confirmar corte');

    expect(await screen.findByText('Clásica · 11 nov a 10 dic 2026, fecha estimada')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Volver a la fecha estimada' })).toBeNull();
    const calendar = screen.getByTestId('calendar').props;
    expect([calendar.minimumDate, calendar.maximumDate].map((date: Date) => date.toISOString().slice(0, 10))).toEqual([
      '2026-11-11',
      '2026-12-22',
    ]);
    await chooseDay('2026-12-09');
    expect(screen.getByText('Fecha de corte: 9 dic 2026')).toBeTruthy();
    await press('Guardar corte');

    expect(await screen.findByRole('header', { name: 'Corte confirmado' })).toBeTruthy();
    expect(to(CONFIRM).map(({ body }) => body)).toEqual([{ version: 4, cutoff: '2026-12-09' }]);
    expect(screen.getByText('2 movimientos cambiaron de corte.')).toBeTruthy();
    for (const label of [
      'Café Ejemplo, $142.50, 10 dic 2026. Pasó de este corte al siguiente',
      'Tienda Azul, devolución de $142.50, 23 dic 2026. Pasó de este corte al anterior',
      'Librería Centro, $142.50, 23 dic 2026. Sigue en el corte siguiente',
    ]) {
      expect(screen.getByLabelText(label)).toBeTruthy();
    }
    expect(announce).toHaveBeenCalledWith('Corte confirmado. 2 movimientos cambiaron de corte.', { queue: true });
    await press('Listo');
    expect(await screen.findByRole('header', { name: 'Movimientos' })).toBeTruthy();
  });

  it('confirms the estimated day as it is', async () => {
    const { to } = server({ [CONFIRM]: [changed({ period: { ...closed, confirmed: true } })] });
    await show();
    await press('Guardar corte');

    expect(await screen.findByText('Ningún movimiento cambió de corte.')).toBeTruthy();
    expect(to(CONFIRM)[0]!.body).toEqual({ version: 4, cutoff: '2026-12-10' });
  });

  it('corrects a confirmed one only with another day, and goes back to the estimate', async () => {
    server({ [CLOSED]: [listed(confirmed)], [REMOVE]: [changed({ period: closed })] });
    await show();

    expect(await screen.findByRole('header', { name: 'Corregir corte' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Guardar corte' })).toBeDisabled();
    await press('Volver a la fecha estimada');

    expect(await screen.findByRole('header', { name: 'Corte con fecha estimada' })).toBeTruthy();
  });

  it.each([
    ['/problems/cutoff-out-of-range', /se cruza con otro corte\. Revisa la fecha/],
    ['/problems/period-open', /sigue abierto/],
    ['/problems/moved-to-future-period', /regrésalos al corte de su fecha/],
    [undefined, /no pudo guardar el cambio/],
  ])('explains %s', async (type, text) => {
    server({ [CONFIRM]: [rejected(409, type)] });
    await show();
    await press('Guardar corte');

    expect(await screen.findByText(text)).toBeTruthy();
  });

  it('explains that the estimate no longer fits', async () => {
    server({ [CLOSED]: [listed(confirmed)], [REMOVE]: [rejected(409, '/problems/cutoff-out-of-range')] });
    await show();
    await press('Volver a la fecha estimada');

    expect(await screen.findByText(/No se puede volver a la fecha estimada/)).toBeTruthy();
  });

  it('shows the current data if another phone changed the account', async () => {
    const { answer, to } = server({ [CONFIRM]: [rejected(409, '/problems/account-changed'), changed()] });
    await show();
    await chooseDayWhenReady('2026-12-08');
    // The same day, but nobody lost an answer here: it is the change of the other phone.
    answer(CLOSED, listed({ ...closed, confirmed: true }));
    answer(ROUTES.accounts, accounts({ ...account, version: 5 }));
    await press('Guardar corte');

    expect(await screen.findByText(/cambió en otro dispositivo/)).toBeTruthy();
    expect(screen.getByText('Fecha de corte: 10 dic 2026')).toBeTruthy();
    await chooseDay('2026-12-09');
    await press('Guardar corte');
    await screen.findByRole('header', { name: 'Corte confirmado' });
    expect(to(CONFIRM)[1]!.body).toEqual({ version: 5, cutoff: '2026-12-09' });
  });

  it('finds out that a change without an answer was saved', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({ [CONFIRM]: [noAnswer, problem(502), rejected(409, '/problems/account-changed')] });
    await show();
    await chooseDayWhenReady('2026-12-09');
    await press('Guardar corte');
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    await press('Regresar');
    expect(jest.mocked(Alert.alert).mock.calls[0]![0]).toBe('No sabemos si se guardó');
    await press('Guardar corte');
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    answer(CLOSED, listed(confirmed));
    await press('Guardar corte');

    expect(await screen.findByText(/Tu cambio sí se guardó/)).toBeTruthy();
  });

  it('says that an earlier attempt was the one saved', async () => {
    const { answer } = server({ [CONFIRM]: [noAnswer, rejected(409, '/problems/account-changed')] });
    await show();
    await chooseDayWhenReady('2026-12-09');
    await press('Guardar corte');
    await screen.findByText(/no sabemos si se guardó/);
    await chooseDay('2026-12-08');
    answer(CLOSED, listed(confirmed));
    await press('Guardar corte');

    expect(await screen.findByText(/^Tu intento anterior sí se guardó/)).toBeTruthy();
    expect(screen.getByText('Fecha de corte: 9 dic 2026')).toBeTruthy();
  });

  it('leaves after an attempt without an answer only if the person confirms', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    server({ [CONFIRM]: [noAnswer] });
    await show();
    await press('Guardar corte');
    await screen.findByText(/no sabemos si se guardó/);
    await press('Regresar');
    await chooseInAlert('Salir');

    expect(screen.queryByRole('header', { name: 'Confirmar corte' })).toBeNull();
  });

  it('says when it is offline or still open', async () => {
    const { answer } = server({ [CLOSED]: [noAnswer] });
    await show();
    await screen.findByRole('button', { name: 'Reintentar' });
    answer(CLOSED, listed({ ...closed, open: true }));
    await press('Reintentar');
    expect(await screen.findByText(/sigue abierto/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Guardar corte' })).toBeNull();
  });

  it('says that the period no longer exists', async () => {
    server({ [CLOSED]: [problem(404)] });
    await show();

    expect(await screen.findByText('Este corte ya no existe')).toBeTruthy();
  });

  it('says that the server is slow to save', async () => {
    const answer = delayed();
    server({ [CONFIRM]: [answer.answer] });
    await show();
    await screen.findByRole('button', { name: 'Guardar corte' });
    jest.useFakeTimers({ doNotFake: ['queueMicrotask', 'setImmediate'] });
    await press('Guardar corte');
    await act(async () => jest.advanceTimersByTime(6_000));
    jest.useRealTimers();

    expect(screen.getByText(SLOW_MESSAGE)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Guardando…' })).toBeDisabled();
    await act(async () => answer.send(changed()));
    expect(await screen.findByRole('header', { name: 'Corte confirmado' })).toBeTruthy();
  });

  const chooseDayWhenReady = async (day: string) => {
    await screen.findByRole('button', { name: 'Guardar corte' });
    await chooseDay(day);
  };
});

describe('moving one purchase', () => {
  const READ = `GET /api/v1/transactions/${bought.id}`;
  const MOVE = `PUT /api/v1/transactions/${bought.id}/period`;
  const EDIT = `PUT /api/v1/transactions/${bought.id}`;
  const next = { number: 3, start: '2026-12-10', cutoff: '2027-01-08', confirmed: false, open: true };
  const detail = (changes: object, shown: object, move?: string) =>
    json({ transaction: { ...bought, ...changes }, period: shown, move, refunds: [], refundable: '142.50', changes: [] });
  const near = detail({ periodNumber: 2 }, confirmed, 'NEXT');
  const moved = detail({ version: 2, periodNumber: 3, movedByHand: true }, next, 'BACK');
  const showPurchase = async () => open({ pathname: '/purchase', params: { id: bought.id } });

  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  const server = (routes: Parameters<typeof fakeServer>[0]) =>
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(account)], [READ]: [near], ...routes });

  it('goes to the next period and back', async () => {
    const { to } = server({ [MOVE]: [moved, detail({ version: 3, periodNumber: 2 }, confirmed, 'NEXT')] });
    await showPurchase();
    await press('Pasar al siguiente corte');

    expect(await screen.findByText('La compra ahora cuenta en el corte del 10 dic 2026 a 8 ene 2027.')).toBeTruthy();
    expect(screen.getByLabelText('Cambio de corte: Movida a mano')).toBeTruthy();
    await press('Regresar al corte de su fecha');

    expect(await screen.findByText('La compra ahora cuenta en el corte del 11 nov a 9 dic 2026.')).toBeTruthy();
    expect(screen.queryByLabelText('Cambio de corte: Movida a mano')).toBeNull();
    expect(to(MOVE).map(({ body }) => body)).toEqual([
      { version: 1, moved: true },
      { version: 2, moved: false },
    ]);
  });

  it('offers nothing if it is not near a confirmed cutoff', async () => {
    server({ [READ]: [detail({}, openPeriod)] });
    await showPurchase();

    await screen.findByRole('button', { name: 'Editar compra' });
    expect(screen.queryByRole('button', { name: /corte/ })).toBeNull();
  });

  it('finds out that a move without an answer was saved', async () => {
    const { answer } = server({ [MOVE]: [noAnswer, rejected(409, '/problems/transaction-changed')] });
    await showPurchase();
    await press('Pasar al siguiente corte');
    expect(await screen.findByText(/no sabemos si cambió de corte/)).toBeTruthy();
    answer(READ, moved);
    await press('Pasar al siguiente corte');

    expect(await screen.findByText(/^La compra ahora cuenta en el corte del 10 dic/)).toBeTruthy();
  });

  it.each([
    ['/problems/transaction-changed', /cambió en otro dispositivo.*no cambió de corte/],
    ['/problems/not-near-confirmed-cutoff', /ya no se puede mover/],
    [undefined, /No pudimos cambiarla de corte/],
  ])('explains %s', async (type, text) => {
    server({ [MOVE]: [rejected(type ? 409 : 429, type)] });
    await showPurchase();
    await press('Pasar al siguiente corte');

    expect(await screen.findByText(text)).toBeTruthy();
  });

  it('says that another date took it back', async () => {
    server({
      [READ]: [moved],
      [EDIT]: [detail({ version: 3, date: '2026-12-08', periodNumber: 2 }, confirmed)],
    });
    await showPurchase();
    await press('Editar compra');
    await fireEvent.press(await screen.findByRole('radio', { name: 'Fecha: Otra fecha' }));
    await chooseDay('2026-12-12');
    await press('Guardar cambios');

    expect(
      await screen.findByText(
        'Tu cambio se guardó. La compra volvió al corte que le toca por su fecha: 11 nov a 9 dic 2026.',
      ),
    ).toBeTruthy();
  });

  it('says in the list that it was moved by hand', async () => {
    server({ [LIST]: [listed({ ...openPeriod, number: 3 }, [{ ...bought, periodNumber: 3, movedByHand: true }])] });
    await open('/transactions');

    expect(await screen.findByText('Movida a mano')).toBeTruthy();
    expect(screen.getByRole('button', { name: /terminación 1 1 1, movida a mano$/ })).toBeTruthy();
  });
});
