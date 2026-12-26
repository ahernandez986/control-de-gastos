import { act, screen } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';
import { router } from 'expo-router';
import { AppState } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { accounts, accountsAfter, banamex, banorte } from './testing/accounts';
import { ROUTES, notice, open, press, profile, storeSession } from './testing/app';
import { BASE_URL, delayed, fakeServer, noAnswer, problem } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const person = { [ROUTES.me]: [profile()], [ROUTES.notice]: [notice()] };
const spent = { ...banamex, spent: '3482.50' };

describe('home', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('shows the spending and the dates of the only account', async () => {
    fakeServer({ ...person, [ROUTES.accounts]: [accounts(spent)] });
    await open();

    expect(await screen.findByText('$3,482.50')).toBeTruthy();
    expect(screen.getByText('Clásica · Banamex')).toBeTruthy();
    expect(screen.getByText('Es lo que has registrado hasta hoy; puede no coincidir con tu banco.')).toBeTruthy();
    expect(screen.getByText('Corte estimado')).toBeTruthy();
    expect(screen.getByText('2 feb 2027')).toBeTruthy();
    expect(screen.queryByRole('button', { name: /^Cuenta/ })).toBeNull();
    expect(screen.queryByText(/Tu corte va en ceros/)).toBeNull();
  });

  it('opens on the last account used and changes to another', async () => {
    const archived = { ...banorte, id: '0b7ad0b0-0000-4000-8000-000000000003', alias: 'Vieja', archived: true };
    fakeServer({ ...person, [ROUTES.accounts]: [accountsAfter({ accountId: banorte.id }, spent, banorte, archived)] });
    await open();

    expect(await screen.findByText('$0.00')).toBeTruthy();
    expect(screen.getByText(/Tu corte va en ceros/)).toBeTruthy();
    await press('Cuenta: Oro · Banorte');
    expect(screen.queryByRole('radio', { name: /Vieja/ })).toBeNull();
    await act(async () => screen.getByRole('radio', { name: /Clásica/ }).props.onClick());
    expect(await screen.findByText('$3,482.50')).toBeTruthy();
  });

  it('does not say that there are no purchases while it may be out of date', async () => {
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)] });
    await open();
    await screen.findByText(/Tu corte va en ceros/);
    const waiting = delayed();
    answer(ROUTES.accounts, waiting.answer);
    await act(async () => router.navigate('/settings'));
    await act(async () => router.navigate('/'));
    expect(await screen.findByText('Actualizando tu gasto…')).toBeTruthy();
    expect(screen.queryByText(/Tu corte va en ceros/)).toBeNull();
    await act(async () => waiting.send(problem(500)));
    expect(await screen.findByText(/No pudimos actualizar tu gasto/)).toBeTruthy();
    expect(screen.queryByText(/Tu corte va en ceros/)).toBeNull();
  });

  it('leads to creating an account when there is none', async () => {
    fakeServer({ ...person });
    await open();
    expect(await screen.findByText('Agrega tu tarjeta para empezar')).toBeTruthy();
    await press('Agregar mi tarjeta');
    expect(await screen.findByLabelText('Nombre de la cuenta')).toBeTruthy();
  });

  it('leads to the cards when all the accounts are archived', async () => {
    fakeServer({ ...person, [ROUTES.accounts]: [accounts({ ...banamex, archived: true })] });
    await open();
    expect(await screen.findByText('No tienes cuentas activas')).toBeTruthy();
    await press('Ver mis tarjetas');
    expect(await screen.findByRole('button', { name: 'Agregar cuenta' })).toBeTruthy();
  });

  it.each([
    ['Sin conexión con el servidor', noAnswer],
    ['Servidor no disponible', problem(500)],
  ])('shows "%s" and retries', async (title, failure) => {
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [failure] });
    await open();
    expect(await screen.findByText(title)).toBeTruthy();
    answer(ROUTES.accounts, accounts(spent));
    await press('Reintentar');
    expect(await screen.findByText('$3,482.50')).toBeTruthy();
  });

  it('keeps the last amount and says that it could not be updated', async () => {
    const { answer } = fakeServer({ ...person, [ROUTES.accounts]: [accounts(spent)] });
    await open();
    await screen.findByText('$3,482.50');
    answer(ROUTES.accounts, noAnswer);
    await act(async () => router.navigate('/settings'));
    await act(async () => router.navigate('/'));
    expect(await screen.findByText(/No pudimos actualizar tu gasto/)).toBeTruthy();
    expect(screen.getByText('$3,482.50')).toBeTruthy();
  });

  it('updates when the app returns from the background, but not after a notification', async () => {
    const listen = jest.spyOn(AppState, 'addEventListener');
    const { to, answer } = fakeServer({ ...person, [ROUTES.accounts]: [accounts(banamex)] });
    await open();
    await screen.findByText('$0.00');
    const emit = async (...states: ('active' | 'inactive' | 'background')[]) =>
      act(async () => states.forEach((state) => listen.mock.calls.forEach(([, listener]) => listener(state))));
    const before = to(ROUTES.accounts).length;
    await emit('inactive', 'active');
    expect(to(ROUTES.accounts)).toHaveLength(before);

    answer(ROUTES.accounts, accounts(spent));
    await emit('inactive', 'background', 'active');
    expect(await screen.findByText('$3,482.50')).toBeTruthy();
  });

  it('shows that it is loading', async () => {
    const waiting = delayed();
    fakeServer({ ...person, [ROUTES.accounts]: [waiting.answer] });
    await open();
    expect(await screen.findByText('Conectando con el servidor…')).toBeTruthy();
    await act(async () => waiting.send(accounts(spent)));
    expect(await screen.findByText('$3,482.50')).toBeTruthy();
  });
});
