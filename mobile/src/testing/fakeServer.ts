export const BASE_URL = 'https://api.example.com';

export const REFRESH_1 = `cdg_rt_${'1'.repeat(43)}`;
export const REFRESH_2 = `cdg_rt_${'2'.repeat(43)}`;

export const tokens = (accessToken: string, refreshToken: string, expiresIn = 900) => ({
  accessToken,
  refreshToken,
  expiresIn,
});

export type Answer = () => Response | Promise<Response>;

const HEALTH = 'GET /actuator/health';
/** Inicio asks for them in almost every test. */
const ACCOUNTS = 'GET /api/v1/credit-accounts';

/** And for what waits for the person, which is usually nothing. */
const PENDING = 'GET /api/v1/ingestions';

interface FakeAccount {
  id: string;
  spent: string;
  spendingLimit?: string;
  currentPeriod: object;
}

export const summaryOf = (accountId: string) => `GET /api/v1/credit-accounts/${accountId}/summary`;

/** What Inicio gets when a test does not describe it: the same total, and nothing else to tell. */
const emptySummary = ({ spent, spendingLimit: amount, currentPeriod: period }: FakeAccount, today: string) =>
  json({
    today,
    daysToCutoff: 16,
    period,
    spent,
    ...(amount && { limit: { amount, percent: 0, difference: amount, state: 'UNDER' } }),
    byCard: [],
    topCategories: [],
    latest: [],
    nearCutoff: { count: 0, transactions: [] },
    pendingPayments: [],
  });

export const json = (body: unknown, status = 200, headers: Record<string, string> = {}): Answer => () =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json', ...headers },
  });

export const problem = (status: number, headers: Record<string, string> = {}) =>
  json({ title: 'Error', status }, status, headers);

export const noAnswer: Answer = () => Promise.reject(new TypeError('Network request failed'));

/** An answer that waits until the test sends it. */
export function delayed() {
  let answer: (response: Response) => void = () => {};
  const response = new Promise<Response>((resolve) => (answer = resolve));
  // Two screens may wait for the same answer, and each one reads it.
  return { answer: async () => (await response).clone(), send: async (value: Answer) => answer(await value()) };
}

export interface Sent {
  route: string;
  authorization: string | null;
  /** Only for the deletion of the account. */
  permission?: string;
  body: unknown;
}

const unexpected: string[] = [];

// The app treats any error as a lack of network, so throwing is not enough to fail the test.
afterEach(() => expect(unexpected.splice(0)).toEqual([]));

/**
 * Replaces the network. Each route takes its answers in order and repeats the last one. A route that
 * nobody described fails the test, so no request goes unnoticed.
 */
export function fakeServer(routes: Record<string, Answer[]>) {
  const sent: Sent[] = [];
  const answers: Record<string, Answer[]> = {
    [HEALTH]: [json({ status: 'UP', groups: [] })],
    [ACCOUNTS]: [json({ today: '2026-12-23', accounts: [] })],
    [PENDING]: [json({ count: 0, withoutAmount: 0, knownAmount: '0.00', notifications: [] })],
    ...routes,
  };
  /** The last accounts that it sent. */
  let accounts: { today: string; accounts: FakeAccount[] } | null = null;
  jest.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
    const request = input as Request;
    const route = `${request.method} ${request.url.replace(BASE_URL, '')}`;
    const text = await request.text();
    sent.push({
      route,
      authorization: request.headers.get('Authorization'),
      permission: request.headers.get('Reauthentication-Permission') ?? undefined,
      body: text ? (JSON.parse(text) as unknown) : null,
    });
    const queue = answers[route];
    const summarized = !queue && accounts?.accounts.find(({ id }) => route === summaryOf(id));
    if (accounts && summarized) {
      return emptySummary(summarized, accounts.today)();
    }
    if (!queue?.[0]) {
      unexpected.push(route);
      throw new Error('Unexpected request');
    }
    const response = await (queue.length > 1 ? queue.shift()! : queue[0])();
    if (route === ACCOUNTS && response.ok) {
      accounts = (await response.clone().json()) as typeof accounts;
    }
    return response;
  });
  return {
    sent,
    to: (route: string) => sent.filter((request) => request.route === route),
    /** Replaces the answers of a route from now on. */
    answer: (route: string, ...next: Answer[]) => (answers[route] = next),
  };
}
