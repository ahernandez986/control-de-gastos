import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, bought, openPeriod, rejected } from './testing/accounts';
import { ROUTES, chooseDay, chooseInAlert, noContent, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';
import { SLOW_MESSAGE } from './ui/useSlow';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const [physical, virtual] = banamex.cards;
const PATH = `/api/v1/transactions/${bought.id}`;
const READ = `GET ${PATH}`;
const EDIT = `PUT ${PATH}`;
const remove = (version: number) => `DELETE ${PATH}?version=${version}`;

const detail = (changes = {}, history: object[] = [], period = openPeriod) =>
  json({ transaction: { ...bought, ...changes }, period, refunds: [], refundable: '142.50', changes: history });

const show = async () => open({ pathname: '/purchase', params: { id: bought.id } });
const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const choose = async (name: string | RegExp) => fireEvent.press(await screen.findByRole('radio', { name }));
const field = (label: string) => screen.getByLabelText(label).props.value as string;

/** The person changes the amount and saves. */
async function editAmount(amount = '99.5') {
  await press('Editar compra');
  await write('Monto en pesos', amount);
  await press('Guardar cambios');
}

// The first test also loads the whole app.
jest.setTimeout(15_000);

describe('one purchase', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  const server = (routes: Parameters<typeof fakeServer>[0]) =>
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex, banorte)], [READ]: [detail()], ...routes });

  it('shows its data and its history, also of a card that no longer exists', async () => {
    const at = { changedAt: '2026-12-23T18:01:00Z' };
    server({
      [READ]: [
        detail({ version: 3, category: undefined }, [
          { field: 'AMOUNT', oldValue: '1142.00', newValue: '142.50', ...at },
          { field: 'CARD', oldValue: 'gone', newValue: physical!.id, ...at },
          { field: 'ACCOUNT', oldValue: banorte.id, newValue: banamex.id, ...at },
          { field: 'CATEGORY', oldValue: 'HEALTH', ...at },
          { field: 'DATE', oldValue: '2026-12-22', newValue: '2026-12-23', ...at },
          { field: 'MERCHANT', oldValue: 'Cafe', newValue: 'Café Ejemplo', ...at },
        ]),
      ],
    });
    await show();

    expect(await screen.findByRole('header', { name: 'Café Ejemplo, $142.50' })).toBeTruthy();
    for (const label of [
      'Fecha: 23 dic 2026',
      'Cuenta: Clásica',
      'Tarjeta: Física, terminación 1 1 1',
      'Categoría: Sin categoría',
      'Corte estimado: 11 dic 2026 a 8 ene 2027',
      'Monto: antes $1,142.00, después $142.50. 23 dic a las 12:01',
      'Tarjeta: antes Tarjeta eliminada, después Física, terminación 1 1 1. 23 dic a las 12:01',
      'Cuenta: antes Oro, después Clásica. 23 dic a las 12:01',
      'Categoría: antes Salud, después Sin categoría. 23 dic a las 12:01',
      'Fecha: antes 22 dic 2026, después 23 dic 2026. 23 dic a las 12:01',
      'Comercio: antes Cafe, después Café Ejemplo. 23 dic a las 12:01',
    ]) {
      expect(screen.getByLabelText(label)).toBeTruthy();
    }
  });

  it('edits every value and says in which period it counts now', async () => {
    const earlier = { ...openPeriod, number: 1, start: '2026-11-11', cutoff: '2026-12-10', open: false };
    const { to } = server({
      [READ]: [detail({ periodNumber: 2 })],
      [EDIT]: [detail({ version: 2, amount: '99.50', merchant: 'Otra', periodNumber: 1 }, [], earlier)],
    });
    await show();
    await press('Editar compra');
    expect(field('Monto en pesos')).toBe('142.50');
    await write('Monto en pesos', '99.5');
    await write('Comercio', ' Otra ');
    await press(/^Tarjeta: Clásica, Física/);
    await choose(/Clásica, Virtual/);
    await choose('Fecha: Otra fecha');
    await chooseDay('2026-12-12');
    await press('Categoría (opcional): Restaurantes');
    await choose('Categoría (opcional): Sin categoría');
    await press('Guardar cambios');

    expect(
      await screen.findByText('Tu cambio se guardó. La compra ahora cuenta en el corte del 11 nov a 10 dic 2026.'),
    ).toBeTruthy();
    expect(screen.getByRole('header', { name: 'Otra, $99.50' })).toBeTruthy();
    expect(to(EDIT).map(({ body }) => body)).toEqual([
      {
        version: 1,
        accountId: banamex.id,
        cardId: virtual!.id,
        amount: '99.50',
        merchant: 'Otra',
        date: '2026-12-12',
      },
    ]);
  });

  it('only says that it was saved when it stays in its period', async () => {
    server({ [EDIT]: [detail({ version: 2, amount: '99.50' })] });
    await show();
    await editAmount();
    expect(await screen.findByText('Tu cambio se guardó.')).toBeTruthy();
  });

  it('sends nothing without changes, and asks before discarding them', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { to } = server({});
    await show();
    await press('Editar compra');
    await press('Guardar cambios');
    await press('Editar compra');
    await press('Regresar');
    expect(alert).not.toHaveBeenCalled();
    await press('Editar compra');
    await write('Comercio', 'Otra');
    await press('Regresar');
    expect(alert.mock.calls[0]![0]).toBe('¿Descartar tus cambios?');
    await chooseInAlert('Descartar');

    expect(await screen.findByRole('header', { name: 'Café Ejemplo, $142.50' })).toBeTruthy();
    expect(to(EDIT)).toEqual([]);
  });

  it('shows the current values after an edit from another phone', async () => {
    const { answer, to } = server({ [EDIT]: [rejected(409, '/problems/transaction-changed')] });
    await show();
    await screen.findByRole('button', { name: 'Editar compra' });
    answer(READ, detail({ version: 2, amount: '7.00' }));
    await editAmount();

    expect(await screen.findByText(/cambió en otro dispositivo.*tu cambio no se guardó/)).toBeTruthy();
    expect(field('Monto en pesos')).toBe('7.00');
    answer(EDIT, detail({ version: 3, amount: '8.00' }));
    await write('Monto en pesos', '8');
    await press('Guardar cambios');
    await screen.findByText('Tu cambio se guardó.');
    expect(to(EDIT).at(-1)!.body).toMatchObject({ version: 2, amount: '8.00' });
  });

  it('recognizes its own change after losing the answer', async () => {
    const { answer } = server({ [EDIT]: [noAnswer, rejected(409, '/problems/transaction-changed')] });
    await show();
    await editAmount();
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    answer(READ, detail({ version: 2, amount: '99.50' }));
    await press('Guardar cambios');
    expect(await screen.findByText('Tu cambio se guardó.')).toBeTruthy();
  });

  it('says that an earlier attempt was saved if the person changed something else', async () => {
    const { answer } = server({ [EDIT]: [problem(502), rejected(409, '/problems/transaction-changed')] });
    await show();
    await editAmount();
    await screen.findByText(/no sabemos si se guardó/);
    answer(READ, detail({ version: 2, amount: '99.50' }));
    await write('Monto en pesos', '50');
    await press('Guardar cambios');
    expect(await screen.findByText(/Tu intento anterior sí se guardó/)).toBeTruthy();
    expect(field('Monto en pesos')).toBe('99.50');
  });

  it('sends again the original values if an earlier attempt may have changed them', async () => {
    const { to } = server({ [EDIT]: [noAnswer, detail()] });
    await show();
    await editAmount();
    await screen.findByText(/no sabemos si se guardó/);
    await write('Monto en pesos', '142.50');
    await press('Guardar cambios');
    await waitFor(() => expect(to(EDIT)).toHaveLength(2));
  });

  it.each([
    ['/problems/daily-edit-limit-reached', 409, /Ya hiciste 15 ediciones hoy/],
    ['/problems/transaction-date-out-of-range', 409, /Esa fecha no se puede usar/],
    ['/problems/account-archived', 409, /Esa cuenta está archivada/],
    ['/problems/merchant-not-allowed', 400, 'Escribe el comercio sin números de tarjeta.'],
    [undefined, 404, /ya no existe. Elige otra/],
    [undefined, 429, /no pudo guardar el cambio/],
  ])('explains %s and keeps what was written', async (type, status, text) => {
    server({ [EDIT]: [rejected(status, type)] });
    await show();
    await editAmount();
    expect((await screen.findAllByText(text)).length).toBeGreaterThan(0);
    expect(field('Monto en pesos')).toBe('99.5');
  });

  it('checks the amount and the merchant before sending', async () => {
    const { to } = server({});
    await show();
    await editAmount('0');
    expect(await screen.findByText('Escribe un monto de 0.01 a 9,999,999.99.')).toBeTruthy();
    expect(to(EDIT)).toEqual([]);
  });

  it('stays in its archived account, which takes no other purchase', async () => {
    server({
      [ROUTES.accounts]: [accounts({ ...banamex, archived: true }, { ...banorte, archived: true })],
      [EDIT]: [detail({ version: 2, amount: '99.50' })],
    });
    await show();
    expect(await screen.findByLabelText('Cuenta: Clásica (archivada)')).toBeTruthy();
    await press('Editar compra');
    await press(/^Tarjeta: Clásica, Física/);
    expect(screen.queryByRole('radio', { name: /Oro/ })).toBeNull();
    await write('Monto en pesos', '99.5');
    await press('Guardar cambios');
    expect(await screen.findByText('Tu cambio se guardó.')).toBeTruthy();
  });

  it('deletes only after confirming', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to } = server({ [remove(1)]: [noContent] });
    await show();
    await press('Borrar compra');
    expect(alert.mock.calls[0]!.slice(0, 2)).toEqual([
      '¿Borrar esta compra?',
      'También se borra su historial. No se puede deshacer.',
    ]);
    expect(to(remove(1))).toEqual([]);
    await chooseInAlert('Borrar');

    expect(await screen.findByText('Tu corte actual')).toBeTruthy();
    expect(to(remove(1))).toHaveLength(1);
    expect(announce).toHaveBeenCalledWith('La compra se borró.', { queue: true });
  });

  it('knows that a repeated deletion was already done', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    server({ [remove(1)]: [noAnswer, rejected(404)] });
    await show();
    await press('Borrar compra');
    await chooseInAlert('Borrar');
    expect(await screen.findByText(/no sabemos si se borró/)).toBeTruthy();
    await press('Borrar compra');
    await chooseInAlert('Borrar');
    expect(await screen.findByText('Tu corte actual')).toBeTruthy();
  });

  it('does not delete what another phone changed', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({ [remove(1)]: [rejected(409, '/problems/transaction-changed')] });
    await show();
    await press('Borrar compra');
    answer(READ, detail({ version: 2, amount: '7.00' }));
    await chooseInAlert('Borrar');
    expect(await screen.findByText(/no se borró/)).toBeTruthy();
    expect(screen.getByRole('header', { name: 'Café Ejemplo, $7.00' })).toBeTruthy();
  });

  it('says that it could not check after a rejected deletion', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({ [remove(1)]: [rejected(409, '/problems/transaction-changed')] });
    await show();
    await press('Borrar compra');
    answer(READ, noAnswer);
    await chooseInAlert('Borrar');
    expect(await screen.findByText(/no se borró\. No pudimos cargar los datos actuales/)).toBeTruthy();
  });

  it('loads what the server has when leaving without knowing if it was saved', async () => {
    const alert = jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { answer } = server({ [EDIT]: [noAnswer] });
    await show();
    await editAmount();
    await screen.findByText(/no sabemos si se guardó/);
    await press('Regresar');
    expect(alert.mock.calls.at(-1)![0]).toBe('No sabemos si se guardó');
    answer(READ, detail({ version: 2, amount: '99.50' }));
    await chooseInAlert('Salir');
    expect(await screen.findByRole('header', { name: 'Café Ejemplo, $99.50' })).toBeTruthy();
  });

  it('does not overwrite an edit that arrived during a rejected one', async () => {
    const { answer } = server({ [EDIT]: [rejected(409, '/problems/account-archived')] });
    await show();
    await screen.findByRole('button', { name: 'Editar compra' });
    answer(READ, detail({ version: 2, amount: '7.00' }));
    await editAmount();
    expect(await screen.findByText(/cambió en otro dispositivo/)).toBeTruthy();
    expect(field('Monto en pesos')).toBe('7.00');
  });

  it('says that the server is slow while it saves', async () => {
    const waiting = delayed();
    server({ [EDIT]: [waiting.answer] });
    await show();
    jest.useFakeTimers({ doNotFake: ['queueMicrotask', 'setImmediate'] });
    await editAmount();
    await act(async () => jest.advanceTimersByTime(6000));
    jest.useRealTimers();
    expect(screen.getByText(SLOW_MESSAGE)).toBeTruthy();
    await act(async () => waiting.send(detail({ version: 2, amount: '99.50' })));
    expect(await screen.findByText('Tu cambio se guardó.')).toBeTruthy();
  });

  it('says that it no longer exists', async () => {
    server({ [READ]: [rejected(404)] });
    await show();
    expect(await screen.findByText('Este movimiento ya no existe')).toBeTruthy();
    await press('Regresar');
    expect(await screen.findByText('Tu corte actual')).toBeTruthy();
  });

  it.each([
    ['Sin conexión con el servidor', noAnswer],
    ['Servidor no disponible', problem(500)],
  ])('shows "%s" and retries', async (title, failure) => {
    const { answer } = server({ [READ]: [failure] });
    await show();
    expect(await screen.findByText(title)).toBeTruthy();
    answer(READ, detail());
    await press('Reintentar');
    expect(await screen.findByRole('header', { name: 'Café Ejemplo, $142.50' })).toBeTruthy();
  });

  it('opens from the list, which loads again after a deletion', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const LIST = `GET /api/v1/transactions?accountId=${banamex.id}`;
    const page = { earlierInstallments: [], today: '2026-12-23', period: openPeriod, spent: '142.50', total: '142.50', count: 1 };
    const { answer } = server({
      [ROUTES.accounts]: [accounts(banamex)],
      [LIST]: [json({ ...page, transactions: [bought] })],
      [remove(1)]: [noContent],
    });
    await open('/transactions');
    await press(/^Café Ejemplo/);
    await press('Borrar compra');
    answer(LIST, json({ ...page, spent: '0.00', total: '0.00', count: 0, transactions: [] }));
    await chooseInAlert('Borrar');

    expect(await screen.findByText('No hay movimientos en este corte.')).toBeTruthy();
    await act(async () => {});
    expect(screen.queryByRole('button', { name: /^Café Ejemplo/ })).toBeNull();
  });

  describe('that the bank cancelled', () => {
    const cancelled = json({
      transaction: { ...bought, version: 2, status: 'CANCELLED', installments: 3 },
      period: openPeriod,
      refunds: [],
      changes: [],
    });

    it('can only be seen or deleted', async () => {
      jest.spyOn(Alert, 'alert').mockImplementation(() => {});
      const { to } = server({ [READ]: [cancelled], [remove(2)]: [noContent] });
      await show();

      expect(await screen.findByRole('header', { name: 'Café Ejemplo, compra cancelada de $142.50' })).toBeTruthy();
      expect(screen.getByText('Tu banco canceló esta compra. No suma en tu gasto.')).toBeTruthy();
      for (const name of ['Editar compra', 'Registrar devolución', 'Pasar al siguiente corte']) {
        expect(screen.queryByRole('button', { name })).toBeNull();
      }
      expect(screen.queryByText(/meses/i)).toBeNull();
      await press('Borrar compra');
      await chooseInAlert('Borrar');
      await waitFor(() => expect(to(remove(2))).toHaveLength(1));
    });

    it('does not say that it counts in a period after trying to move it', async () => {
      const moved = json({
        transaction: { ...bought, movedByHand: true },
        period: openPeriod,
        refunds: [],
        refundable: '142.50',
        changes: [],
        move: { moved: true, period: openPeriod },
      });
      const { answer } = server({ [READ]: [moved], [`PUT ${PATH}/period`]: [rejected(409, '/problems/transaction-changed')] });
      await show();
      await screen.findByText('Borrar compra');
      answer(READ, cancelled);
      await press(/corte de su fecha/);

      expect(await screen.findByText('Tu banco canceló esta compra; tu cambio no se guardó.')).toBeTruthy();
      expect(screen.queryByText(/ahora cuenta/)).toBeNull();
    });

    it('closes the form of someone who was editing it', async () => {
      const { answer } = server({ [EDIT]: [rejected(409, '/problems/transaction-changed')] });
      await show();
      await press('Editar compra');
      await write('Monto en pesos', '99.5');
      answer(READ, cancelled);
      await press('Guardar cambios');

      expect(await screen.findByText('Tu banco canceló esta compra. No suma en tu gasto.')).toBeTruthy();
      expect(screen.getByText('Tu banco canceló esta compra; tu cambio no se guardó.')).toBeTruthy();
      expect(screen.queryByText('Guardar cambios')).toBeNull();
    });
  });
});
