import { act, screen } from 'expo-router/testing-library';
import { useFonts } from 'expo-font';

import * as keychain from '../__mocks__/expo-secure-store';
import { getBaseUrl } from './api/baseUrl';
import { mayReport, startErrorReports } from './errors/errorReports';
import { HOME, ROUTES, demoProfile, notice, open, profile, storeSession } from './testing/app';
import { BASE_URL, fakeServer, type Answer } from './testing/fakeServer';

jest.mock('expo-font');
jest.mock('./api/baseUrl');
jest.mock('./errors/errorReports', () => ({
  ...jest.requireActual<object>('./errors/errorReports'),
  startErrorReports: jest.fn(),
}));

const DSN = 'https://0123456789abcdef0123456789abcdef@sentry.example.com/1';

describe('start of the error reports', () => {
  beforeEach(() => {
    keychain.items.clear();
    jest.clearAllMocks();
    jest.mocked(useFonts).mockReturnValue([true, null]);
    jest.mocked(getBaseUrl).mockReturnValue(BASE_URL);
    process.env.EXPO_PUBLIC_SENTRY_DSN = DSN;
  });
  afterEach(() => {
    delete process.env.EXPO_PUBLIC_SENTRY_DSN;
    jest.restoreAllMocks();
  });

  it.each<[string, boolean, Answer, string, boolean]>([
    ['whoever accepted the version that names Sentry', false, profile('4'), '4', true],
    ['whoever only accepted the previous one', false, profile('3'), '4', false],
    ['the demo', true, demoProfile, '4', false],
  ])('the app gives its own session, for %s', async (_, demo, me, current, allowed) => {
    storeSession({ demo });
    fakeServer({ [ROUTES.me]: [me], [ROUTES.notice]: [notice(current)] });
    await open();
    await (current === '4' && !allowed && !demo
      ? screen.findByText('Actualizamos el aviso de privacidad')
      : screen.findByText(HOME));
    await act(async () => {});

    expect(startErrorReports).toHaveBeenCalledTimes(1);
    const [session, settings] = jest.mocked(startErrorReports).mock.calls[0];
    expect(settings).toEqual({ dsn: DSN, testAlert: false, production: true });
    expect(mayReport(session.getState())).toBe(allowed);
  });
});
