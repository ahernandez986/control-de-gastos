import { act, screen } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { router } from 'expo-router';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, banamex, banorte, rejected } from './testing/accounts';
import { ROUTES, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, noAnswer } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };

/** Each visit to the tab asks again. */
async function visitHome() {
  await act(async () => router.navigate('/'));
  await act(async () => router.navigate('/cards'));
}

describe('cards', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('lists the accounts with their estimated dates', async () => {
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex, banorte)] });
    await open('/cards');

    expect(await screen.findByText('Clásica')).toBeTruthy();
    expect(screen.getByText('Límite de gasto: $15,000.00')).toBeTruthy();
    expect(screen.getByText('Sin límite de gasto')).toBeTruthy();
    expect(screen.getAllByText('Corte estimado')).toHaveLength(2);
    expect(screen.getAllByText('8 ene 2027')).toHaveLength(2);
    expect(screen.getAllByText('2 feb 2027')).toHaveLength(2);
    expect(screen.getByText('Las fechas son estimadas. Confírmalas con tu estado de cuenta.')).toBeTruthy();
    expect(screen.getByText('Corte parcial: cuenta desde el 23 dic 2026.')).toBeTruthy();
    expect(screen.getAllByText(/Corte parcial/)).toHaveLength(1);
    expect(screen.getAllByText(/días inhábiles/)).toHaveLength(1);
    expect(screen.getByLabelText('Física, terminación 1 1 1')).toBeTruthy();
    expect(screen.getByLabelText('Virtual, terminación 2 2 2, En línea')).toBeTruthy();
    expect(screen.getByLabelText('Cuenta, terminación 4 4 4 4')).toBeTruthy();
    expect(screen.queryByText(/Atajos/)).toBeNull();
  });

  it('does not offer an eleventh account', async () => {
    const ten = Array.from({ length: 10 }, (_, i) => ({ ...banorte, id: `0b7ad0b0-0000-4000-8000-0000000001${i}0` }));
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(...ten)] });
    await open('/cards');

    expect(await screen.findByText('Llegaste al máximo de 10 cuentas.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Agregar cuenta' })).toBeNull();
  });

  it.each([
    ['Sin conexión con el servidor', noAnswer],
    ['Servidor no disponible', rejected(500)],
  ])('shows "%s" and retries', async (title, answer) => {
    const { answer: next } = fakeServer({ ...person, [ROUTES.accounts]: [answer] });
    await open('/cards');
    expect(await screen.findByText(title)).toBeTruthy();

    next(ROUTES.accounts, accounts());
    await press('Reintentar');
    expect(await screen.findByText('Aún no tienes cuentas')).toBeTruthy();
  });

  it('keeps the list and says so when it cannot be updated', async () => {
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)] });
    await open('/cards');
    await screen.findByText('Clásica');
    answer(ROUTES.accounts, noAnswer);
    await visitHome();

    expect(await screen.findByText(/Quizá no veas los últimos cambios/)).toBeTruthy();
    expect(screen.getByText('Clásica')).toBeTruthy();
    answer(ROUTES.accounts, accounts(banamex, banorte));
    await press('Reintentar');
    expect(await screen.findByText('Oro')).toBeTruthy();
    expect(screen.queryByText(/Quizá no veas/)).toBeNull();
  });

  it('ignores an old answer that arrives after a new one', async () => {
    const old = delayed();
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [old.answer] });
    await open('/cards');
    await screen.findByText('Conectando con el servidor…');
    answer(ROUTES.accounts, accounts(banamex));
    await visitHome();
    expect(await screen.findByText('Clásica')).toBeTruthy();

    await act(async () => old.send(accounts()));
    expect(screen.getByText('Clásica')).toBeTruthy();
  });

  it('explains a slow server', async () => {
    const waiting = delayed();
    fakeServer({ ...person, [ROUTES.accounts]: [waiting.answer] });
    await open('/cards');
    expect(await screen.findByText('Conectando con el servidor…')).toBeTruthy();
    expect(await screen.findByText('El servidor está iniciando…', {}, { timeout: 7_000 })).toBeTruthy();

    await act(async () => waiting.send(accounts(banamex)));
    expect(await screen.findByText('Clásica')).toBeTruthy();
  }, 15_000);
});
