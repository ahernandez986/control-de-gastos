import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo, Alert, AppState } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, accountsAfter, banamex, banorte, period, rejected } from './testing/accounts';
import { ROUTES, chooseDay, chooseInAlert, demoProfile, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer } from './testing/fakeServer';
import { dayOf } from './ui/dates';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const [physical, virtual] = banamex.cards;
const saved = {
  type: 'PURCHASE',
  id: '0c7ad0b0-0000-4000-8000-000000000001',
  accountId: banamex.id,
  cardId: physical!.id,
  amount: '142.50',
  merchant: 'Café Ejemplo',
  date: '2026-12-23',
  periodNumber: 1,
};

const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const choose = async (name: string | RegExp) => fireEvent.press(await screen.findByRole('radio', { name }));
const save = () => press('Guardar compra');

async function fill() {
  await open('/new-purchase');
  await write('Monto en pesos', '142.5');
  await write('Comercio', 'Café Ejemplo');
}

describe('new purchase', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('records the usual purchase with only the amount and the merchant', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to, answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accountsAfter({ accountId: banamex.id, cardId: virtual!.id }, banamex, banorte)],
      [ROUTES.createPurchase]: [json({ ...saved, cardId: virtual!.id }, 201)],
    });
    await open();
    await press('Registrar una compra o devolución');
    await write('Monto en pesos', '142.5');
    await write('Comercio', 'Café Ejemplo');
    answer(ROUTES.accounts, accounts({ ...banamex, spent: '142.50' }, banorte));
    await save();

    expect(await screen.findByText('$142.50')).toBeTruthy();
    expect(screen.getByText('Tu compra se guardó.')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Tu compra se guardó.', { queue: true });
    expect(to(ROUTES.createPurchase).map(({ body }) => body)).toEqual([
      {
        requestId: expect.stringMatching(/^[0-9a-f-]{36}$/),
        type: 'PURCHASE',
        accountId: banamex.id,
        cardId: virtual!.id,
        amount: '142.50',
        merchant: 'Café Ejemplo',
        date: '2026-12-23',
      },
    ]);
  });

  it('changes the card, the date and the category', async () => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts({ ...banamex, startsOn: '2026-12-15' }, banorte)],
      [ROUTES.createPurchase]: [json(saved, 201)],
    });
    await fill();
    await press('Tarjeta: Clásica, Física, terminación 1 1 1');
    await choose('Tarjeta: Clásica, Virtual, terminación 2 2 2');
    expect(screen.queryByRole('radio', { name: /^Tarjeta/ })).toBeNull();
    await choose('Fecha: Otra fecha');
    const { minimumDate, maximumDate, timeZoneName } = screen.getByTestId('calendar').props;
    expect([minimumDate, maximumDate].map(dayOf)).toEqual(['2026-12-15', '2026-12-23']);
    expect(timeZoneName).toBe('America/Mexico_City');
    await chooseDay('2026-12-16');
    expect(screen.getByText('Fecha de la compra: 16 dic 2026')).toBeTruthy();
    await press('Categoría (opcional): Sin categoría');
    await choose('Categoría (opcional): Restaurantes');
    await save();

    await waitFor(() => expect(to(ROUTES.createPurchase)).toHaveLength(1));
    expect(to(ROUTES.createPurchase)[0]!.body).toMatchObject({
      cardId: virtual!.id,
      date: '2026-12-16',
      category: 'RESTAURANTS',
    });
  });

  it('opens the calendar when the date is before the other account started', async () => {
    const later = { ...banorte, startsOn: '2026-12-20' };
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex, later)] });
    await open('/new-purchase');
    await choose('Fecha: Otra fecha');
    await chooseDay('2026-12-15');
    await press(/^Tarjeta: /);
    await choose('Tarjeta: Oro');
    expect(screen.queryByTestId('calendar')).toBeNull();
    await choose('Fecha: Otra fecha');
    expect(screen.getByText('Fecha de la compra: 20 dic 2026')).toBeTruthy();
    expect(dayOf(screen.getByTestId('calendar').props.minimumDate)).toBe('2026-12-20');
  });

  it('asks before leaving a purchase that may have been recorded', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)], [ROUTES.createPurchase]: [noAnswer] });
    await fill();
    await save();
    await screen.findByText(/no sabemos si se guardó/);
    await press('Regresar');
    expect(jest.mocked(Alert.alert).mock.calls[0]![1]).toMatch(/podría duplicarse/);
    expect(screen.getByLabelText('Comercio')).toBeTruthy();
    await chooseInAlert('Salir');
    expect(await screen.findByText('Gasto del corte')).toBeTruthy();
    expect(screen.queryByLabelText('Comercio')).toBeNull();
  });

  it('never chooses another card when the chosen one is gone', async () => {
    const { answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex, banorte)],
      [ROUTES.createPurchase]: [rejected(404)],
    });
    await fill();
    answer(ROUTES.accounts, accounts(banorte));
    await save();
    expect(await screen.findByRole('button', { name: 'Tarjeta: Elige una tarjeta' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Guardar compra' })).toBeDisabled();
  });

  it('opens one form with a double tap on the button of the bar', async () => {
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)] });
    await open();
    const button = await screen.findByRole('button', { name: 'Registrar una compra o devolución' });
    await act(async () => {
      fireEvent.press(button);
      fireEvent.press(button);
    });
    await screen.findByLabelText('Comercio');
    await press('Regresar');
    expect(await screen.findByText('Gasto del corte')).toBeTruthy();
    expect(screen.queryByLabelText('Comercio')).toBeNull();
  });

  it('does not offer the days before the account started', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    fakeServer({ ...person, [ROUTES.accounts]: [accounts({ ...banamex, startsOn: '2026-12-23' }, banorte)] });
    await open('/new-purchase');
    expect(await screen.findByRole('radio', { name: 'Fecha: Hoy' })).toBeChecked();
    expect(screen.queryByRole('radio', { name: 'Fecha: Ayer' })).toBeNull();
    // The other account started earlier.
    await press(/^Tarjeta: /);
    await choose('Tarjeta: Oro');
    await choose('Fecha: Ayer');
    await press(/^Tarjeta: /);
    await choose(/terminación 1 1 1/);

    expect(screen.getByText('Esta cuenta empieza el 23 dic 2026. Elige otra fecha.')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Esta cuenta empieza el 23 dic 2026. Elige otra fecha.', { queue: true });
    expect(screen.getByRole('button', { name: 'Guardar compra' })).toBeDisabled();
    await choose('Fecha: Hoy');
    expect(screen.getByRole('button', { name: 'Guardar compra' })).toBeEnabled();
  });

  it('explains what is wrong before asking the server', async () => {
    const { to } = fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)] });
    await open('/new-purchase');
    await save();

    expect(await screen.findByText('Escribe dónde compraste.')).toBeTruthy();
    expect(screen.getByText('Revisa los datos marcados. Escribe un monto de 0.01 a 9,999,999.99.')).toBeTruthy();
    await write('Comercio', '4000 0000 0000 0002');
    await save();
    expect(screen.getByText('Escribe el comercio sin números de tarjeta.')).toBeTruthy();
    expect(to(ROUTES.createPurchase)).toHaveLength(0);
  });

  it('keeps what was written without connection, and retries the same request', async () => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [ROUTES.createPurchase]: [noAnswer, json(saved, 200)],
    });
    await fill();
    await save();
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    expect(screen.getByLabelText('Monto en pesos').props.value).toBe('142.5');
    expect(screen.getByLabelText('Comercio').props.value).toBe('Café Ejemplo');
    await save();

    expect(await screen.findByText('Tu compra se guardó.')).toBeTruthy();
    const [first, second] = to(ROUTES.createPurchase);
    expect(second!.body).toEqual(first!.body);
  });

  it('retries the same purchase after the day or the last card used changes', async () => {
    const listen = jest.spyOn(AppState, 'addEventListener');
    const { to, answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [ROUTES.createPurchase]: [noAnswer, json(saved, 200)],
    });
    await fill();
    await save();
    await screen.findByText(/no sabemos si se guardó/);
    const lastUsed = { accountId: banamex.id, cardId: virtual!.id };
    answer(ROUTES.accounts, json({ today: '2026-12-24', lastUsed, accounts: [banamex] }));
    await act(async () =>
      (['background', 'active'] as const).forEach((state) =>
        listen.mock.calls.forEach(([, listener]) => listener(state)),
      ),
    );
    expect(await screen.findByRole('radio', { name: 'Fecha: Ayer' })).toBeChecked();
    await save();

    await waitFor(() => expect(to(ROUTES.createPurchase)).toHaveLength(2));
    const [first, second] = to(ROUTES.createPurchase);
    expect(second!.body).toEqual(first!.body);
  });

  it('sends one request with a double tap', async () => {
    const waiting = delayed();
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [ROUTES.createPurchase]: [waiting.answer],
    });
    await fill();
    const button = screen.getByRole('button', { name: 'Guardar compra' });
    await act(async () => {
      button.props.onClick?.();
      button.props.onClick?.();
    });
    fireEvent.press(button);
    expect(await screen.findByRole('button', { name: 'Guardando…' })).toBeDisabled();
    // What was sent cannot change on the screen.
    expect(screen.getByRole('button', { name: 'Regresar' })).toBeDisabled();
    expect(screen.getByRole('button', { name: /^Tarjeta/ })).toBeDisabled();
    expect(screen.getByLabelText('Comercio').props.editable).toBe(false);

    await act(async () => waiting.send(json(saved, 201)));
    expect(await screen.findByText('Tu compra se guardó.')).toBeTruthy();
    expect(to(ROUTES.createPurchase)).toHaveLength(1);
  });

  it('says that the purchase belongs to an earlier period', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts({ ...banamex, currentPeriod: { ...period, number: 2 } })],
      [ROUTES.createPurchase]: [json(saved, 201)],
    });
    await fill();
    await save();
    expect(
      await screen.findByText('Tu compra se guardó en un corte anterior, así que no suma al actual.'),
    ).toBeTruthy();
  });

  it('shows what an earlier attempt recorded', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [ROUTES.createPurchase]: [noAnswer, rejected(409, '/problems/transaction-already-created')],
    });
    await fill();
    await save();
    await screen.findByText(/no sabemos si se guardó/);
    await write('Monto en pesos', '99');
    await save();

    expect(await screen.findByText('Esta compra ya se había guardado')).toBeTruthy();
    expect(screen.getByText(/\$142\.50 en Café Ejemplo/)).toBeTruthy();
    await press('Ver mi corte');
    expect(await screen.findByText('Gasto del corte')).toBeTruthy();
  });

  it.each([
    [409, '/problems/daily-limit-reached', /Ya registraste 200 movimientos hoy/, 0],
    [409, '/problems/demo-limit-reached', /El demo guarda hasta 200 movimientos/, 0],
    [409, '/problems/transaction-date-out-of-range', /Esa fecha no se puede usar/, 1],
    [409, '/problems/account-archived', /Esa cuenta está archivada/, 1],
    [400, '/problems/merchant-not-allowed', /^Escribe el comercio sin números/, 0],
    [404, undefined, /ya no existe/, 1],
    [400, undefined, /no pudo guardar la compra/, 0],
    [502, undefined, /falló, así que no sabemos si se guardó/, 0],
  ])('explains %i %s and keeps what was written', async (status, type, text, loads) => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts(banamex)],
      [ROUTES.createPurchase]: [rejected(status, type)],
    });
    await fill();
    const before = to(ROUTES.accounts).length;
    await save();

    expect((await screen.findAllByText(text)).length).toBeGreaterThan(0);
    expect(screen.getByLabelText('Comercio').props.value).toBe('Café Ejemplo');
    expect(to(ROUTES.accounts)).toHaveLength(before + loads);
  });

  it('leads to creating an account when there is none', async () => {
    fakeServer({ ...person });
    await open('/new-purchase');
    expect((await screen.findAllByText('Agrega tu tarjeta para empezar')).length).toBeGreaterThan(0);
    await press('Agregar mi tarjeta');
    expect(await screen.findByLabelText('Nombre de la cuenta')).toBeTruthy();
  });

  it('loads the accounts before showing the form', async () => {
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [noAnswer] });
    await open('/new-purchase');
    expect(await screen.findByRole('button', { name: 'Regresar' })).toBeTruthy();
    expect(screen.queryByLabelText('Comercio')).toBeNull();
    answer(ROUTES.accounts, accounts(banamex));
    await press('Reintentar');
    expect(await screen.findByLabelText('Comercio')).toBeTruthy();
  });

  it('asks a demo for invented data', async () => {
    storeSession({ demo: true });
    fakeServer({ [ROUTES.me]: [demoProfile], [ROUTES.accounts]: [accounts(banamex)] });
    await open('/new-purchase');
    expect(await screen.findByText('Es una cuenta de prueba: usa datos inventados.')).toBeTruthy();
  });
});
