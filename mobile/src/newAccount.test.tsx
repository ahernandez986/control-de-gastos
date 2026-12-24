import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { AccessibilityInfo } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, preview, rejected } from './testing/accounts';
import { ROUTES, chooseDay, demoProfile, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, json, noAnswer } from './testing/fakeServer';
import { dayOf } from './ui/dates';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };

const write = async (label: string, text: string) => fireEvent.changeText(await screen.findByLabelText(label), text);
const choose = async (name: string | RegExp) => fireEvent.press(await screen.findByRole('radio', { name }));

/** Up to the step that asks since when it counts. */
async function fillForm() {
  await open('/cards');
  await press('Agregar cuenta');
  await write('Nombre de la cuenta', 'Clásica');
  await write('Día de corte', '10');
  await write('Terminación de la tarjeta 1', '111');
  await press('Continuar');
}

async function fillAll() {
  await fillForm();
  await choose(/Desde el inicio del corte/);
}

describe('new account', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('creates an account and shows it in the list', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to, answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [json(banamex, 201)],
    });
    await fillForm();
    expect(await screen.findByText('Corte estimado: 8 ene 2027')).toBeTruthy();
    expect(screen.getByText('Pago estimado: 2 feb 2027')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('¿Desde cuándo cuenta?', { queue: true });
    // The person must choose since when it counts.
    expect(screen.getByRole('button', { name: 'Guardar cuenta' })).toBeDisabled();
    await choose(/Desde hoy \(23 dic 2026\)/);
    expect(screen.getByText(/será parcial/)).toBeTruthy();
    await choose(/Desde el inicio del corte \(11 dic 2026\)/);
    expect(screen.queryByText(/será parcial/)).toBeNull();
    answer(ROUTES.accounts, accounts(banamex));
    await press('Guardar cuenta');

    expect(await screen.findByText('Física •• 111')).toBeTruthy();
    expect(announce).toHaveBeenCalledWith('Tu cuenta se guardó.', { queue: true });
    expect(to(ROUTES.previewAccount)[0]!.body).toEqual({ bank: 'BANAMEX', cutoffDay: 10, paymentDays: 20 });
    expect(to(ROUTES.createAccount).map(({ body }) => body)).toEqual([
      {
        requestId: expect.stringMatching(/^[0-9a-f-]{36}$/),
        bank: 'BANAMEX',
        alias: 'Clásica',
        cutoffDay: 10,
        paymentDays: 20,
        startsOn: '2026-12-11',
        cards: [{ ending: '111', type: 'PHYSICAL' }],
      },
    ]);
  });

  it('never says that there are no accounts after creating one', async () => {
    const { answer } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [json(banamex, 201)],
    });
    await fillAll();
    answer(ROUTES.accounts, noAnswer);
    await press('Guardar cuenta');

    expect(await screen.findByText('Sin conexión con el servidor')).toBeTruthy();
    expect(screen.queryByText('Aún no tienes cuentas')).toBeNull();
  });

  it('creates an account of Banorte without cards, from another day', async () => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [json(banorte, 201)],
    });
    await open('/new-account');
    await choose('Banco: Banorte');
    expect(screen.queryByLabelText('Terminación de la tarjeta 1')).toBeNull();
    await write('Nombre de la cuenta', 'Oro');
    await write('Terminación de la cuenta', '4444');
    await write('Día de corte', '10');
    await write('Límite de gasto (opcional)', '15,000');
    await press('Continuar');
    await choose(/Otra fecha/);
    const { minimumDate, maximumDate } = screen.getByTestId('calendar').props;
    expect([minimumDate, maximumDate].map(dayOf)).toEqual(['2026-12-12', '2026-12-22']);
    await chooseDay('2026-12-15');
    expect(screen.getByText('Desde el 15 dic 2026')).toBeTruthy();
    await press('Guardar cuenta');

    await waitFor(() => expect(to(ROUTES.createAccount)).toHaveLength(1));
    expect(to(ROUTES.createAccount)[0]!.body).toMatchObject({
      bank: 'BANORTE',
      notificationEnding: '4444',
      spendingLimit: '15000.00',
      startsOn: '2026-12-15',
      cards: [],
    });
  });

  it('adds and removes cards', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [json(banamex, 201)],
    });
    await open('/new-account');
    await write('Nombre de la cuenta', 'Clásica');
    await write('Día de corte', '10');
    await write('Terminación de la tarjeta 1', '999');
    // Banamex needs at least one.
    expect(screen.queryByRole('button', { name: 'Quitar la tarjeta 1' })).toBeNull();
    await press('Agregar otra tarjeta');
    await write('Terminación de la tarjeta 2', '222');
    await choose('Tipo de la tarjeta 2: Virtual');
    await press('Quitar la tarjeta 1');
    expect(announce).toHaveBeenCalledWith('Se agregó la tarjeta 2.', { queue: true });
    expect(announce).toHaveBeenCalledWith('Se quitó la tarjeta 1.', { queue: true });
    await press('Continuar');
    await choose(/Desde hoy/);
    await press('Guardar cuenta');

    await waitFor(() => expect(to(ROUTES.createAccount)).toHaveLength(1));
    expect(to(ROUTES.createAccount)[0]!.body).toMatchObject({ cards: [{ ending: '222', type: 'VIRTUAL' }] });
  });

  it('explains what is wrong before asking the server', async () => {
    const announce = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    const { to } = fakeServer({ ...person });
    await open('/new-account');
    await press('Continuar');

    expect(await screen.findByText('Escribe un nombre para reconocer la cuenta.')).toBeTruthy();
    expect(screen.getByText('Escribe un día del 1 al 31.')).toBeTruthy();
    expect(screen.getByText('Escribe los últimos 3 dígitos.')).toBeTruthy();
    const problem = 'Revisa los datos marcados. Escribe un nombre para reconocer la cuenta.';
    expect(screen.getByText(problem)).toBeTruthy();
    expect(announce).toHaveBeenCalledWith(problem, { queue: true });
    await write('Nombre de la cuenta', 'Clásica');
    expect(screen.queryByText(/para reconocer la cuenta/)).toBeNull();
    expect(screen.getByText('Escribe un día del 1 al 31.')).toBeTruthy();
    expect(to(ROUTES.previewAccount)).toHaveLength(0);
  });

  it('retries with the same request, so that nothing is duplicated', async () => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [noAnswer, json(banamex, 200)],
    });
    await fillAll();
    await press('Guardar cuenta');
    expect(await screen.findByText(/no sabemos si se guardó/)).toBeTruthy();
    await press('Guardar cuenta');

    expect(await screen.findByText('Aún no tienes cuentas')).toBeTruthy();
    const [first, second] = to(ROUTES.createAccount);
    expect(second!.body).toEqual(first!.body);
  });

  it('sends one request with a double tap', async () => {
    const waiting = delayed();
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [waiting.answer],
    });
    await fillAll();
    const button = screen.getByRole('button', { name: 'Guardar cuenta' });
    await act(async () => {
      button.props.onClick?.();
      button.props.onClick?.();
    });
    fireEvent.press(button);
    expect(await screen.findByRole('button', { name: 'Guardando…' })).toBeDisabled();
    // What was sent cannot change on the screen.
    expect(screen.getByRole('button', { name: 'Regresar' })).toBeDisabled();
    expect(screen.getByRole('radio', { name: /Desde hoy/ })).toBeDisabled();

    await waitFor(() => expect(to(ROUTES.createAccount)).toHaveLength(1));
    await act(async () => waiting.send(json(banamex, 201)));
    expect(to(ROUTES.createAccount)).toHaveLength(1);
  });

  it.each([
    ['/problems/account-already-created', 'Esta cuenta ya se había guardado'],
    ['/problems/account-limit-reached', 'Ya tienes 10 cuentas, que es el máximo.'],
    ['/problems/start-date-out-of-range', /Las fechas cambiaron/],
  ])('explains %s', async (type, text) => {
    const { to } = fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview), json({ ...preview, today: '2026-12-24' })],
      [ROUTES.createAccount]: [rejected(409, type)],
    });
    await fillAll();
    await press('Guardar cuenta');

    expect(await screen.findByText(text)).toBeTruthy();
    const again = type.endsWith('out-of-range');
    expect(to(ROUTES.previewAccount)).toHaveLength(again ? 2 : 1);
    if (again) {
      expect(screen.getByRole('button', { name: 'Guardar cuenta' })).toBeDisabled();
    }
  });

  it('returns to the name that the server did not accept', async () => {
    fakeServer({
      ...person,
      [ROUTES.accounts]: [accounts()],
      [ROUTES.previewAccount]: [json(preview)],
      [ROUTES.createAccount]: [rejected(400, '/problems/alias-not-allowed')],
    });
    await fillAll();
    await press('Guardar cuenta');

    expect((await screen.findAllByText('Usa un nombre sin número de tarjeta ni vigencia.')).length).toBeGreaterThan(0);
    expect(screen.getByLabelText('Nombre de la cuenta').props.value).toBe('Clásica');
  });

  it('keeps what was written when the server does not answer', async () => {
    fakeServer({ ...person, [ROUTES.accounts]: [accounts()], [ROUTES.previewAccount]: [noAnswer] });
    await fillForm();
    expect(await screen.findByText('Sin conexión con el servidor')).toBeTruthy();
    await press('Regresar a los datos');

    expect((await screen.findByLabelText('Nombre de la cuenta')).props.value).toBe('Clásica');
  });

  it('cancels the wait for the dates', async () => {
    const waiting = delayed();
    fakeServer({ ...person, [ROUTES.accounts]: [accounts()], [ROUTES.previewAccount]: [waiting.answer] });
    await fillForm();
    await press('Cancelar');
    expect((await screen.findByLabelText('Nombre de la cuenta')).props.value).toBe('Clásica');

    await act(async () => waiting.send(json(preview)));
    expect(screen.queryByText('¿Desde cuándo cuenta?')).toBeNull();
  });

  it('asks a demo for invented data', async () => {
    storeSession({ demo: true });
    fakeServer({ [ROUTES.me]: [demoProfile] });
    await open('/new-account');

    expect(await screen.findByText('Es una cuenta de prueba: usa datos inventados.')).toBeTruthy();
  });
});
