import { act, screen, waitFor } from 'expo-router/testing-library';
import * as Clipboard from 'expo-clipboard';
import { useFonts } from 'expo-font';
import * as WebBrowser from 'expo-web-browser';
import { AccessibilityInfo, Alert, AppState } from 'react-native';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import {
  HOME,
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
import { BASE_URL, delayed, fakeServer, json, noAnswer, problem } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');

const TOKEN = `cdg_ing_${'t'.repeat(43)}`;
const PERMISSION = 'p'.repeat(43);
const START = `/api/v1/auth/reauth/start?request_id=${'r'.repeat(43)}`;
const createdAt = '2026-12-29T18:00:00Z';

const none = json({});
const active = (lastUsedAt?: string) => json({ active: { deviceName: 'iPhone 17', createdAt, lastUsedAt } });
const created = json({ token: TOKEN, deviceName: 'iPhone 17', createdAt }, 201);
const expired = json({ type: '/problems/reauthentication-required', title: 'Forbidden', status: 403 }, 403);

function start(routes: Parameters<typeof fakeServer>[0] = {}, values: Record<string, string> = { code: 'c'.repeat(43) }) {
  const server = fakeServer({
    [ROUTES.me]: [profile()],
    [ROUTES.notice]: [notice()],
    [ROUTES.captureToken]: [none],
    [ROUTES.reauth]: [json({ startPath: START })],
    [ROUTES.reauthExchange]: [json({ permission: PERMISSION, expiresIn: 300 })],
    [ROUTES.createCaptureToken]: [created],
    ...routes,
  });
  googleReturns(() => (server.to(ROUTES.reauth).at(-1)!.body as { state: string }).state, values);
  return server;
}

const openScreen = () => open('/connect-shortcuts');

describe('connect Shortcuts', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    jest.mocked(Clipboard.setStringAsync).mockResolvedValue(true);
    jest.spyOn(Alert, 'alert').mockImplementation(() => {});
    storeSession();
  });
  afterEach(() => jest.restoreAllMocks());

  it('opens from the settings, and says that there is no token', async () => {
    const { to } = start();
    await open('/settings');
    await press(/^Conectar Atajos/);

    expect(await screen.findByText('No tienes un token activo.')).toBeTruthy();
    expect(screen.getByText('Este token solo puede registrar compras. No puede leer tus datos.')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Crear token' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Revocar el token' })).toBeNull();
    expect(screen.queryByText(/No vence/)).toBeNull();
    expect(to(ROUTES.reauth)).toHaveLength(0);
  });

  it.each([
    [undefined, 'Sin usar todavía'],
    [new Date(Date.now() - 2 * 3_600_000).toISOString(), 'Último uso hace 2 h'],
  ])('shows the device and the last use (%s)', async (lastUsedAt, text) => {
    start({ [ROUTES.captureToken]: [active(lastUsedAt)] });
    await openScreen();

    expect(await screen.findByText('Atajos · iPhone 17')).toBeTruthy();
    expect(screen.getByText(text)).toBeTruthy();
    expect(screen.getByText(/No vence y sigue funcionando aunque cierres sesión/)).toBeTruthy();
  });

  it('creates it with the permission of Google, shows it once and never stores it', async () => {
    const { to } = start();
    await openScreen();
    await press('Crear token');

    expect(await screen.findByText(TOKEN)).toBeTruthy();
    expect(screen.getByText(/no volveremos a mostrarlo/)).toBeTruthy();
    expect(WebBrowser.openAuthSessionAsync).toHaveBeenCalledWith(BASE_URL + START, expect.any(String), {
      preferEphemeralSession: true,
    });
    expect(to(ROUTES.createCaptureToken).map(({ permission }) => permission)).toEqual([PERMISSION]);
    expect([...keychain.items.values()].join()).not.toContain('cdg_ing_');

    await press('Copiar token');
    await screen.findByText(/Token copiado/);
    await press('Listo');
    expect(await screen.findByText('Sin usar todavía')).toBeTruthy();
    expect(screen.queryByText(TOKEN)).toBeNull();
  });

  it('asks before leaving without copying the token, and then forgets it', async () => {
    start({ [ROUTES.captureToken]: [none, active()] });
    await openScreen();
    await press('Crear token');
    await screen.findByText(TOKEN);
    await press('Regresar');
    expect(jest.mocked(Alert.alert).mock.calls[0]![0]).toBe('¿Salir sin copiar el token?');
    expect(screen.getByText(TOKEN)).toBeTruthy();
    await chooseInAlert('Salir');
    expect(screen.queryByText(TOKEN)).toBeNull();

    await press('Regresar');
    expect(await screen.findByText(HOME)).toBeTruthy();
  });

  it('copies it only for this phone and for ten minutes', async () => {
    start();
    await openScreen();
    await press('Crear token');
    const before = Date.now();
    await press('Copiar token');

    expect(await screen.findByText(/Token copiado/)).toBeTruthy();
    const [text, options] = jest.mocked(Clipboard.setStringAsync).mock.calls[0]!;
    expect(text).toBe(TOKEN);
    expect(options?.ios?.localOnly).toBe(true);
    const lifetime = options!.ios!.expiresAt!.getTime() - before;
    expect(lifetime).toBeGreaterThanOrEqual(600_000);
    expect(lifetime).toBeLessThan(605_000);
  });

  it.each([
    ['refuses', () => Promise.resolve(false)],
    ['fails', () => Promise.reject(new Error('invented'))],
  ])('explains how to copy it by hand if the phone %s', async (_, answer) => {
    start();
    jest.mocked(Clipboard.setStringAsync).mockImplementation(answer);
    await openScreen();
    await press('Crear token');
    await press('Copiar token');

    expect(await screen.findByText(/mantén presionado el texto/)).toBeTruthy();
    expect(screen.getByText(TOKEN).props.selectable).toBe(true);
  });

  it('does not read the token aloud', async () => {
    start();
    await openScreen();
    await press('Crear token');

    expect((await screen.findByText(TOKEN)).props.accessibilityLabel).not.toContain('cdg_ing_');
  });

  it('tells VoiceOver that the token is shown only once', async () => {
    const announced = jest.spyOn(AccessibilityInfo, 'announceForAccessibilityWithOptions');
    start();
    await openScreen();
    await press('Crear token');
    await screen.findByText(TOKEN);

    expect(announced).toHaveBeenCalledWith('Token creado. Cópialo ahora: no volveremos a mostrarlo.', { queue: true });
  });

  /** Runs what the app does when iOS changes its state. */
  function appState() {
    const listen = jest.spyOn(AppState, 'addEventListener');
    return (...states: ('active' | 'inactive' | 'background')[]) =>
      act(async () => {
        for (const state of states) {
          new Set(listen.mock.calls.map(([, listener]) => listener)).forEach((listener) => listener(state));
        }
      });
  }

  it('hides the token from the app switcher, and shows it again', async () => {
    const goTo = appState();
    start();
    await openScreen();
    await press('Crear token');
    await screen.findByText(TOKEN);

    await goTo('inactive');
    expect(screen.queryByText(TOKEN)).toBeNull();
    await goTo('background', 'active');
    expect(await screen.findByText(TOKEN)).toBeTruthy();
  });

  it('updates the last use when the person returns from Shortcuts', async () => {
    const goTo = appState();
    start({ [ROUTES.captureToken]: [active(), active(new Date(Date.now() - 60_000).toISOString())] });
    await openScreen();
    await screen.findByText('Sin usar todavía');
    await goTo('background', 'active');

    expect(await screen.findByText(/^Último uso/)).toBeTruthy();
  });

  it('ignores an old state that arrives after revoking', async () => {
    const goTo = appState();
    const old = delayed();
    start({ [ROUTES.captureToken]: [active(), old.answer], [ROUTES.revokeCaptureToken]: [noContent] });
    await openScreen();
    await screen.findByText('Atajos · iPhone 17');
    await goTo('background', 'active');
    await press('Revocar el token');
    await chooseInAlert('Revocar');
    await screen.findByText('No tienes un token activo.');
    await act(async () => old.send(active()));

    expect(screen.getByText('No tienes un token activo.')).toBeTruthy();
  });

  it('warns before replacing a token', async () => {
    const { to } = start({ [ROUTES.captureToken]: [active()] });
    await openScreen();
    await press('Crear token nuevo');

    expect(jest.mocked(Alert.alert).mock.calls[0]![1]).toBe(
      'El token actual dejará de funcionar y tendrás que cambiarlo en Atajos.',
    );
    expect(to(ROUTES.reauth)).toHaveLength(0);
    await chooseInAlert('Continuar');
    expect(await screen.findByText(TOKEN)).toBeTruthy();
  });

  it('revokes it after asking, without Google', async () => {
    const { to } = start({ [ROUTES.captureToken]: [active()], [ROUTES.revokeCaptureToken]: [noContent] });
    await openScreen();
    await press('Revocar el token');
    expect(to(ROUTES.revokeCaptureToken)).toHaveLength(0);

    await chooseInAlert('Revocar');
    expect(await screen.findByText('El token se revocó. Atajos ya no puede registrar compras.')).toBeTruthy();
    expect(screen.getByText('No tienes un token activo.')).toBeTruthy();
    expect(to(ROUTES.reauth)).toHaveLength(0);
  });

  it.each([
    ['no answer', noAnswer, /no sabemos si el token se revocó/],
    ['a failure', problem(500), /no pudo revocar el token/],
  ])('does not say that it revoked the token with %s', async (_, answer, text) => {
    start({ [ROUTES.captureToken]: [active()], [ROUTES.revokeCaptureToken]: [answer] });
    await openScreen();
    await press('Revocar el token');
    await chooseInAlert('Revocar');

    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.getByText('Atajos · iPhone 17')).toBeTruthy();
  });

  it('does not revoke twice', async () => {
    const answer = delayed();
    const { to } = start({ [ROUTES.captureToken]: [active()], [ROUTES.revokeCaptureToken]: [answer.answer] });
    await openScreen();
    await press('Revocar el token');
    await chooseInAlert('Revocar');
    await chooseInAlert('Revocar');
    expect(screen.getByRole('button', { name: 'Crear token nuevo' })).toBeDisabled();
    await act(async () => answer.send(noContent));

    expect(to(ROUTES.revokeCaptureToken)).toHaveLength(1);
  });

  it.each([
    ['no answer', noAnswer, /No sabemos si el token se creó/],
    ['a failure of the server', problem(500), /No sabemos si el token se creó/],
    ['a token with another format', json({ token: 'short', deviceName: 'iPhone 17', createdAt }, 201), /No sabemos si el token se creó/],
    ['an expired permission', expired, /La confirmación venció y no cambiamos nada/],
    ['too many attempts', problem(429), /no pudo crear el token/],
  ])('explains %s, and shows the real state', async (_, answer, text) => {
    start({ [ROUTES.captureToken]: [none, active()], [ROUTES.createCaptureToken]: [answer] });
    await openScreen();
    await press('Crear token');

    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.getByText('Atajos · iPhone 17')).toBeTruthy();
    expect(screen.queryByText('Tu token de Atajos')).toBeNull();
  });

  it('keeps the explanation if the state does not load either', async () => {
    start({ [ROUTES.captureToken]: [none, noAnswer, active()], [ROUTES.createCaptureToken]: [noAnswer] });
    await openScreen();
    await press('Crear token');
    expect(await screen.findByText(/No sabemos si el token se creó/)).toBeTruthy();

    await press('Reintentar');
    expect(await screen.findByText('Atajos · iPhone 17')).toBeTruthy();
    expect(screen.getByText(/No sabemos si el token se creó/)).toBeTruthy();
  });

  it('creates nothing with another Google account, and can go back', async () => {
    const { to } = start({}, { error: 'unauthorized_account' });
    await openScreen();
    await press('Crear token');

    expect(await screen.findByText('Esa es otra cuenta de Google')).toBeTruthy();
    expect(screen.getByText(/No cambiamos nada\./)).toBeTruthy();
    expect(to(ROUTES.createCaptureToken)).toHaveLength(0);
    await press('Regresar');
    expect(await screen.findByText('No tienes un token activo.')).toBeTruthy();
  });

  it('explains that the person closed the browser', async () => {
    const { to } = start();
    jest
      .mocked(WebBrowser.openAuthSessionAsync)
      .mockResolvedValue({ type: 'cancel' as WebBrowser.WebBrowserResultType });
    await openScreen();
    await press('Crear token');

    expect(await screen.findByText('No confirmaste tu identidad. No cambiamos nada.')).toBeTruthy();
    expect(to(ROUTES.createCaptureToken)).toHaveLength(0);
  });

  it.each([
    [noAnswer, 'Sin conexión con el servidor'],
    [problem(503), 'Servidor no disponible'],
  ])('explains that the state did not load, and recovers', async (answer, title) => {
    start({ [ROUTES.captureToken]: [answer, none] });
    await openScreen();
    expect(await screen.findByText(title)).toBeTruthy();

    await press('Reintentar');
    expect(await screen.findByText('No tienes un token activo.')).toBeTruthy();
  });

  it('opens the guide, which copies the address of this server and asks it nothing', async () => {
    const { to, sent } = start({ [ROUTES.captureToken]: [active()] });
    await openScreen();
    await screen.findByText('Atajos · iPhone 17');
    const before = sent.length;
    await press('Ver cómo conectar Atajos');

    expect(await screen.findByRole('header', { name: 'Cómo conectar Atajos' })).toBeTruthy();
    expect(screen.getByText(`${BASE_URL}/api/v1/ingestions`).props.selectable).toBe(true);
    await press('Copiar dirección');
    expect(await screen.findByText('Dirección copiada. Pégala en Atajos.')).toBeTruthy();
    expect(jest.mocked(Clipboard.setStringAsync).mock.calls.map(([text]) => text)).toEqual([
      `${BASE_URL}/api/v1/ingestions`,
    ]);
    expect(sent).toHaveLength(before);

    await press('Regresar');
    expect(await screen.findByText('Atajos · iPhone 17')).toBeTruthy();
    await waitFor(() => expect(to(ROUTES.captureToken)).toHaveLength(2));
  });

  it('says exactly what the server expects', async () => {
    start();
    await open('/shortcut-guide');

    for (const literal of ['source', 'BANAMEX_APP', 'body', 'Prueba de conexión', 'Authorization', 'Bearer']) {
      expect(await screen.findByText(literal)).toBeTruthy();
    }
    expect(screen.getByText(/método POST y el cuerpo JSON/)).toBeTruthy();
    expect(screen.getByText(/escribe BANORTE_APP/)).toBeTruthy();
    expect(screen.getByText(/duplica el atajo, cambia “source” y elige la otra app. Usa el mismo token/)).toBeTruthy();
    expect(screen.getByText(/registra tu tarjeta con su terminación/)).toBeTruthy();
  });

  it('warns in the guide about Wallet, sharing the shortcut and repeated purchases', async () => {
    start();
    await open('/shortcut-guide');

    expect(await screen.findByText(/elige la app de tu banco, no Wallet/)).toBeTruthy();
    expect(screen.getByText('No compartas el atajo: contiene tu token.')).toBeTruthy();
    expect(screen.getByText(/también la registras a mano, aparecerá dos veces/)).toBeTruthy();
    expect(screen.getByText(/regístrala a mano/)).toBeTruthy();
  });

  it('tests the connection with a text that the server does not record', async () => {
    start();
    await open('/shortcut-guide');

    // Without an amount, the server answers IGNORED and keeps nothing.
    expect((await screen.findByText('Prueba de conexión')).props.children).not.toMatch(/[$\d]/);
    expect(screen.getByText(/Si responde IGNORED, la conexión funciona/)).toBeTruthy();
  });

  it.each([
    ['refuses', () => Promise.resolve(false)],
    ['fails', () => Promise.reject(new Error('invented'))],
  ])('explains how to copy the address by hand if the phone %s', async (_, answer) => {
    start();
    jest.mocked(Clipboard.setStringAsync).mockImplementation(answer);
    await open('/shortcut-guide');
    await press('Copiar dirección');

    expect(await screen.findByText(/No pudimos copiar la dirección/)).toBeTruthy();
  });

  it('explains why the demo cannot, without asking the server', async () => {
    fakeServer({ [ROUTES.me]: [demoProfile] });
    storeSession({ demo: true });
    await openScreen();

    expect(await screen.findByText(/El demo no puede conectar Atajos, porque crear un token pide/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: /token/i })).toBeNull();
  });
});
