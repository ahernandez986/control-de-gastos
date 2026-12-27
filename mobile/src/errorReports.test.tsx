import type { ErrorEvent } from '@sentry/react-native';
import { act, render } from '@testing-library/react-native';
import { Component, type ReactNode } from 'react';
import { Text } from 'react-native';

import { cleanEvent } from './errors/cleanEvent';
import type { Session, SessionState } from './session/session';

// The other tests use a replacement.
jest.unmock('@sentry/react-native');
jest.mock('expo-constants', () => ({ __esModule: true, default: { expoConfig: { version: '1.2.3' } } }));

const DSN = 'https://0123456789abcdef0123456789abcdef@sentry.example.com/1';
const SECRET = 'invented_secret_42';

/** Where React Native sends the errors that nobody catches. */
const phoneErrors = (
  globalThis as unknown as {
    ErrorUtils: {
      getGlobalHandler: () => (error: unknown, fatal: boolean) => void;
      setGlobalHandler: (handler: (error: unknown, fatal: boolean) => void) => void;
      reportError: (error: unknown) => void;
      reportFatalError: (error: unknown) => void;
    };
  }
).ErrorUtils;

const PROFILE = {
  id: '00000000-0000-4000-8000-000000000001',
  name: `Ana ${SECRET}`,
  email: `${SECRET}@example.com`,
  demo: false,
  privacyNotice: { version: '4', acceptedAt: '2026-12-26T12:00:00Z' },
};

function signedIn(change: object = {}): SessionState {
  return {
    status: 'signedIn',
    demo: false,
    profile: PROFILE,
    profileFailed: false,
    noticeOutdated: false,
    ...change,
  } as SessionState;
}

/** What a phone would send, with the real library. Each test loads it again, because it is global. */
function start({ state = signedIn(), dsn = DSN, testAlert = false } = {}) {
  let current = state;
  const listeners = new Set<() => void>();
  const session = {
    getState: () => current,
    subscribe: (listener: () => void) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
  } as unknown as Session;
  const reports = jest.requireActual<typeof import('./errors/errorReports')>('./errors/errorReports');
  reports.startErrorReports(session, { dsn, testAlert, production: true });
  return {
    ...reports,
    change(next: SessionState) {
      current = next;
      listeners.forEach((listener) => listener());
    },
  };
}

// The first test compiles the library.
jest.setTimeout(60_000);

let requests: { url: string; headers: unknown; body: string }[];
const handler = phoneErrors.getGlobalHandler();
const originalFetch = global.fetch;

/** Long enough for an event that would leave. */
async function settle() {
  await act(async () => {
    await jest.advanceTimersByTimeAsync(3000);
  });
}

function events(): ErrorEvent[] {
  return requests.map(({ body }) => {
    const [, item, payload, ...rest] = body.trim().split('\n');
    expect(JSON.parse(item).type).toBe('event');
    expect(rest).toEqual([]);
    return JSON.parse(payload) as ErrorEvent;
  });
}

beforeEach(() => {
  jest.resetModules();
  jest.useFakeTimers();
  requests = [];
  phoneErrors.setGlobalHandler(() => {});
  global.fetch = jest.fn(async (url: string, { headers, body }: { headers: unknown; body: string }) => {
    requests.push({ url: String(url), headers, body: typeof body === 'string' ? body : new TextDecoder().decode(body) });
    return new Response('{}', { status: 200 });
  }) as unknown as typeof fetch;
});

afterEach(() => {
  jest.useRealTimers();
  phoneErrors.setGlobalHandler(handler);
  global.fetch = originalFetch;
  // The library keeps its client outside its modules.
  const Sentry = jest.requireActual<typeof import('@sentry/react-native')>('@sentry/react-native');
  Sentry.getCurrentScope().setClient(undefined);
});

test('an error leaves with its type and place, and nothing else', async () => {
  const { reportError } = start();
  const error = Object.assign(new TypeError(`Cannot read ${SECRET}`, { cause: new Error(SECRET) }), {
    amount: SECRET,
    componentStack: `\n    in ${SECRET}`,
  });

  reportError(error);
  await settle();

  expect(requests).toHaveLength(1);
  expect(JSON.stringify(requests)).not.toContain(SECRET);
  const [event] = events();
  expect(Object.keys(event).sort()).toEqual([
    'environment',
    'event_id',
    'exception',
    'level',
    'platform',
    'release',
    'sdk',
    'timestamp',
  ]);
  expect(event).toMatchObject({ environment: 'production', level: 'error', platform: 'javascript' });
  expect(event.release).toBe('1.2.3');
  // The library asks Sentry not to take the address of the phone from the connection.
  expect(event.sdk?.settings).toEqual({ infer_ip: 'never' });
  const [exception] = event.exception!.values!;
  expect(Object.keys(exception).sort()).toEqual(['stacktrace', 'type']);
  expect(exception.type).toBe('TypeError');
  const frames = exception.stacktrace!.frames!;
  expect(frames.at(-1)).toMatchObject({ filename: 'src/errorReports.test.tsx' });
  for (const frame of frames) {
    expect(['colno', 'filename', 'function', 'in_app', 'lineno']).toEqual(expect.arrayContaining(Object.keys(frame)));
    expect(frame.filename).toMatch(/^(src|node_modules)\/|^[\w.-]+$/);
  }
});

test('what the library or someone else adds does not leave', async () => {
  const { reportError } = start();
  const Sentry = jest.requireActual<typeof import('@sentry/react-native')>('@sentry/react-native');
  Sentry.setUser({ id: SECRET, email: SECRET, ip_address: '192.0.2.7' });
  Sentry.setTag('merchant', SECRET);
  Sentry.setExtra('amount', SECRET);
  Sentry.setContext('purchase', { name: SECRET });
  Sentry.addBreadcrumb({ message: SECRET });
  await fetch(`https://api.example.com/${SECRET}`, { headers: { Authorization: SECRET }, body: '' });
  requests = [];

  reportError(new Error('x'));
  await settle();

  expect(requests).toHaveLength(1);
  expect(JSON.stringify(requests)).not.toMatch(new RegExp(`${SECRET}|192\\.0\\.2\\.7`));
});

test.each<[string, SessionState]>([
  ['the session is loading', { status: 'loading' }],
  ['nobody signed in', { status: 'signedOut', reason: null }],
  ['the demo is in use', signedIn({ demo: true, profile: { ...PROFILE, demo: true, privacyNotice: undefined } })],
  ['the server says that it is the demo', signedIn({ profile: { ...PROFILE, demo: true } })],
  ['the phone says that it is the demo', signedIn({ demo: true })],
  ['the profile has not arrived', signedIn({ profile: null })],
  ['no notice was accepted', signedIn({ profile: { ...PROFILE, privacyNotice: undefined } })],
  ['only version 3 was accepted', signedIn({ profile: { ...PROFILE, privacyNotice: { version: '3' } } })],
  ['the version is not a number', signedIn({ profile: { ...PROFILE, privacyNotice: { version: 'x' } } })],
])('nothing leaves when %s', async (_, state) => {
  const { reportError, change } = start({ state });

  reportError(new Error('x'));
  phoneErrors.reportError(new RangeError('x'));
  await settle();
  expect(requests).toEqual([]);

  // And what happened before is not sent later.
  change(signedIn());
  await settle();
  expect(requests).toEqual([]);
});

test('it stops when the person signs out and works with a later notice', async () => {
  const { reportError, change } = start({
    state: signedIn({ profile: { ...PROFILE, privacyNotice: { version: '10' } } }),
  });
  reportError(new TypeError('x'));
  await settle();
  expect(requests).toHaveLength(1);

  change({ status: 'signedOut', reason: null });
  reportError(new RangeError('x'));
  await settle();
  expect(requests).toHaveLength(1);
});

test('a failure of the library itself does not leave', async () => {
  const { reportError } = start();
  const Sentry = jest.requireActual<typeof import('@sentry/react-native')>('@sentry/react-native');
  const fail = jest.fn((event: object) => event).mockImplementationOnce(() => {
    throw new Error(SECRET);
  });
  Sentry.getClient()!.addEventProcessor(fail as never);

  reportError(new Error('x'));
  await settle();
  expect(fail).toHaveBeenCalledTimes(1);
  expect(requests).toEqual([]);

  // Nor anything else that does not come from an error.
  Sentry.captureFeedback({ message: SECRET });
  Sentry.captureMessage(SECRET);
  await settle();
  expect(JSON.stringify(requests)).not.toContain(SECRET);
  requests = [];

  // And the next error is still reported.
  reportError(new RangeError('x'));
  await settle();
  expect(events()).toHaveLength(1);
});

test('a report that fails does not become another error', () => {
  const { reportError } = start();
  // Its name cannot become a text.
  expect(() => reportError(Object.assign(new Error('x'), { name: Object.create(null) }))).not.toThrow();
});

test('an error that is its own cause does not block the app', async () => {
  const { reportError } = start();
  const error: Error = new RangeError('x');
  error.cause = Object.assign(new Error('x'), { cause: error });

  reportError(error);
  await settle();

  expect(events()[0].exception!.values![0].type).toBe('RangeError');
});

test('an error of the demo is not sent if a person signs in right after', async () => {
  const { reportError, change } = start({ state: signedIn({ demo: true }) });
  reportError(new Error('x'));
  change(signedIn());
  await settle();
  expect(requests).toEqual([]);
});

test('an error is not sent if the person signs out right after', async () => {
  const { reportError, change } = start();
  reportError(new Error('x'));
  change({ status: 'signedOut', reason: null });
  await settle();
  expect(requests).toEqual([]);
});

test('a message of several lines that looks like code does not leave', async () => {
  const { reportError } = start();
  reportError(new Error(`Uno\n    at Tienda ${SECRET} (/abc:1:2)\n    at ${SECRET} (otra cosa)`));
  await settle();
  expect(requests).toHaveLength(1);
  expect(JSON.stringify(requests)).not.toMatch(new RegExp(`${SECRET}|Tienda|otra cosa`));
});

test.each([`${SECRET}`, { amount: SECRET }, null])('%p thrown instead of an error leaves without its content', async (value) => {
  const { reportError } = start();
  reportError(value);
  await settle();
  expect(requests).toHaveLength(1);
  expect(JSON.stringify(requests)).not.toMatch(new RegExp(`${SECRET}|amount`));
});

test('a rejected promise that nobody handles is reported', async () => {
  let reject = (_id: number, _error: unknown) => {};
  const engine = globalThis as { HermesInternal?: unknown };
  engine.HermesInternal = {
    hasPromise: () => true,
    enablePromiseRejectionTracker: (options: { onUnhandled: typeof reject }) => (reject = options.onUnhandled),
  };
  try {
    start();
    reject(1, new RangeError(SECRET));
    await settle();
  } finally {
    delete engine.HermesInternal;
  }
  expect(events()[0].exception!.values![0].type).toBe('RangeError');
  expect(requests[0].body).not.toContain(SECRET);
});

test('without a DSN nothing starts', async () => {
  const { reportError } = start({ dsn: '', testAlert: true });

  reportError(new Error('x'));
  await settle();

  const Sentry = jest.requireActual<typeof import('@sentry/react-native')>('@sentry/react-native');
  expect(Sentry.getClient()).toBeUndefined();
  expect(requests).toEqual([]);
});

test('an error that nobody catches is reported, and the phone still handles it', async () => {
  const phone = jest.fn();
  phoneErrors.setGlobalHandler(phone);
  start();
  const error = new RangeError(SECRET);

  phoneErrors.reportFatalError(error);
  await settle();

  expect(events()[0]).toMatchObject({ level: 'fatal', exception: { values: [{ type: 'RangeError' }] } });
  expect(phone).toHaveBeenCalledWith(error, true);
});

test('the same error is sent once per hour, and another one is not held back', async () => {
  const { reportError } = start();
  const fail = () => reportError(new TypeError(String(Math.random())));

  for (let i = 0; i < 5; i++) {
    fail();
  }
  await settle();
  expect(requests).toHaveLength(1);

  reportError(new RangeError('x'));
  await settle();
  // Without a report of how many were held back.
  expect(events()).toHaveLength(2);

  await jest.advanceTimersByTimeAsync(60 * 60 * 1000);
  fail();
  await settle();
  expect(requests).toHaveLength(3);
});

test('the test alert is thrown once, when it may be reported', async () => {
  const { change } = start({ state: signedIn({ profile: null }), testAlert: true });
  await settle();

  change(signedIn());
  expect(() => jest.advanceTimersByTime(1)).toThrow(expect.objectContaining({ name: 'TestAlertError' }));
  change(signedIn());
  expect(() => jest.advanceTimersByTime(1)).not.toThrow();
});

test('an error of a screen is reported and thrown again', async () => {
  start();
  const { RenderErrors } = jest.requireActual<typeof import('./errors/RenderErrors')>('./errors/RenderErrors');
  const silence = jest.spyOn(console, 'error').mockImplementation(() => {});
  const seen: unknown[] = [];
  class Phone extends Component<{ children: ReactNode }, { failed: boolean }> {
    override state = { failed: false };
    static getDerivedStateFromError() {
      return { failed: true };
    }
    override componentDidCatch(error: unknown) {
      seen.push(error);
    }
    override render() {
      return this.state.failed ? null : this.props.children;
    }
  }
  const error = new RangeError(SECRET);
  function Broken(): ReactNode {
    throw error;
  }

  await render(
    <Phone>
      <RenderErrors>
        <Broken />
      </RenderErrors>
    </Phone>,
  );
  await settle();
  silence.mockRestore();

  expect(seen).toEqual([error]);
  expect(requests).toHaveLength(1);
  expect(events()[0].exception!.values![0].type).toBe('RangeError');
  expect(requests[0].body).not.toContain(SECRET);
});

test('without errors, the content does not change', async () => {
  const { RenderErrors } = jest.requireActual<typeof import('./errors/RenderErrors')>('./errors/RenderErrors');
  const screen = await render(
    <RenderErrors>
      <Text>Hola</Text>
    </RenderErrors>,
  );
  expect(screen.getByText('Hola')).toBeTruthy();
});

test.each([
  // As Expo Go and Metro write them. The addresses and the user are invented.
  ['http://192.0.2.10:8081/node_modules/expo-router/entry.bundle?platform=ios&dev=true', 'node_modules/expo-router/entry.bundle'],
  ['http://192.0.2.10:8081/node_modules/expo-router/entry.bundle//&platform=ios', 'node_modules/expo-router/entry.bundle'],
  ['http://192.0.2.10:8081/index.bundle?platform=ios', 'index.bundle'],
  ['/home/ana/projects/app/mobile/src/app/(tabs)/index.tsx', 'src/app/(tabs)/index.tsx'],
  ['/home/ana/src/app/mobile/src/home/HomeScreen.tsx', 'src/home/HomeScreen.tsx'],
  ['/home/ana/app/mobile/node_modules/@sentry/core/src/client.ts', 'node_modules/@sentry/core/src/client.ts'],
  ['/home/ana/secret.txt', null],
  ['http://192.0.2.10:8081', null],
  ['192.0.2.10', null],
  ['', null],
  [undefined, null],
])('the path %s becomes %s', (filename, expected) => {
  const event = cleanEvent({
    type: undefined,
    exception: { values: [{ type: 'Error', stacktrace: { frames: [{ filename }] } }] },
  });
  expect(event.exception!.values![0].stacktrace!.frames!.map((frame) => frame.filename)).toEqual(
    expected ? [expected] : [],
  );
});

test('a type or a function that is not a name of the code does not leave', () => {
  const event = cleanEvent({
    type: undefined,
    exception: {
      values: [{ type: 'Compra en Tienda Inventada', stacktrace: { frames: [{ filename: '/src/a.ts', function: 'ana@example.com' }] } }],
    },
  });
  expect(event.exception!.values![0]).toMatchObject({
    type: 'Error',
    stacktrace: { frames: [{ filename: 'src/a.ts', function: undefined }] },
  });
});
