import { useFonts } from 'expo-font';
import { act, fireEvent, screen, waitFor } from 'expo-router/testing-library';
import * as WebBrowser from 'expo-web-browser';
import { Alert } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { banamex } from './testing/accounts';
import {
  HOME,
  RETURN,
  ROUTES,
  chooseInAlert,
  demoProfile,
  googleReturns,
  noContent,
  notice,
  open,
  press,
  profile,
  storeSession,
} from './testing/app';
import { BASE_URL, REFRESH_1, REFRESH_2, delayed, fakeServer, json, problem, summaryOf, tokens } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const DEMO = 'POST /api/v1/auth/demo';
const EXCHANGE = 'POST /api/v1/auth/exchange';
const LOADING = /Conectando con el servidor|El servidor está iniciando|Actualizando tu gasto/;
const accounts = (spent: string) => json({ today: '2026-12-23', accounts: [{ ...banamex, spent }] });

/** The person touches nothing after entering: no tab, no button. */
const seeSpending = async (amount: string) => {
  expect(await screen.findByText(amount)).toBeTruthy();
  expect(screen.getByText(HOME)).toBeTruthy();
  // The amount comes with the accounts, and the rest of the screen with the summary.
  await waitFor(() => expect(screen.queryByText(LOADING)).toBeNull());
};

describe('Inicio loads by itself right after entering', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
  });
  afterEach(() => jest.restoreAllMocks());

  const server = (answers: Parameters<typeof fakeServer>[0] = {}) =>
    fakeServer({
      [ROUTES.notice]: [notice()],
      [DEMO]: [json(tokens('access-1', REFRESH_1))],
      [EXCHANGE]: [json(tokens('access-1', REFRESH_1))],
      [ROUTES.me]: [demoProfile],
      [ROUTES.accounts]: [accounts('1250.00')],
      ...answers,
    });

  it('with the demo', async () => {
    const { to } = server();
    await open();
    await press('Probar demo sin cuenta');
    await seeSpending('$1,250.00');
    expect(to(ROUTES.accounts)).toHaveLength(1);
    expect(to(summaryOf(banamex.id))).toHaveLength(1);
  });

  it('with Google', async () => {
    const { to } = server({ [ROUTES.me]: [profile()] });
    googleReturns(
      () => new URL(jest.mocked(WebBrowser.openAuthSessionAsync).mock.calls[0]![0]).searchParams.get('state')!,
      { code: 'c'.repeat(43) },
      RETURN,
    );
    await open();
    await press('Continuar con Google');
    await seeSpending('$1,250.00');
    expect(to(ROUTES.accounts)).toHaveLength(1);
    expect(to(summaryOf(banamex.id))).toHaveLength(1);
  });

  it('with the session of the phone', async () => {
    storeSession();
    const { to } = server({ [ROUTES.me]: [profile()] });
    await open();
    await seeSpending('$1,250.00');
    expect(to(ROUTES.accounts)).toHaveLength(1);
    expect(to(summaryOf(banamex.id))).toHaveLength(1);
  });

  it('when the server takes long to answer', async () => {
    const slow = delayed();
    server({ [ROUTES.accounts]: [slow.answer] });
    await open();
    await press('Probar demo sin cuenta');
    await screen.findByText(HOME);
    expect(await screen.findByText(LOADING)).toBeTruthy();
    await act(async () => slow.send(accounts('1250.00')));
    await seeSpending('$1,250.00');
  });

  it('and offers to try again if the server fails', async () => {
    server({ [ROUTES.accounts]: [problem(503), accounts('1250.00')] });
    await open();
    await press('Probar demo sin cuenta');
    await fireEvent.press(await screen.findByRole('button', { name: 'Reintentar' }));
    await seeSpending('$1,250.00');
  });

  it('also after signing out and entering again', async () => {
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    const { to } = server({
      [DEMO]: [json(tokens('access-1', REFRESH_1)), json(tokens('access-2', REFRESH_2))],
      [ROUTES.accounts]: [accounts('1250.00'), accounts('480.00')],
      [ROUTES.logout]: [noContent],
    });
    await open();
    await press('Probar demo sin cuenta');
    await seeSpending('$1,250.00');
    await fireEvent.press(screen.getByRole('button', { name: /^Ajustes/ }));
    await press('Cerrar sesión');
    await chooseInAlert('Cerrar sesión');
    await press('Probar demo sin cuenta');
    await seeSpending('$480.00');
    expect(to(ROUTES.accounts).map(({ authorization }) => authorization)).toEqual(['Bearer access-1', 'Bearer access-2']);
  });

  it('and no longer says that a purchase was saved after leaving and coming back', async () => {
    storeSession();
    server({ [ROUTES.me]: [profile()] });
    await open({ pathname: '/', params: { savedId: 'one', savedType: 'PURCHASE' } });
    expect(await screen.findByText('Tu compra se guardó.')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: /^Tarjetas/ }));
    await fireEvent.press(await screen.findByRole('button', { name: /^Inicio/ }));
    await seeSpending('$1,250.00');
    expect(screen.queryByText('Tu compra se guardó.')).toBeNull();
  });
});
