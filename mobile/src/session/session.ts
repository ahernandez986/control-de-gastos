import { callApi } from '../api/callApi';
import { checkHealth } from '../api/checkHealth';
import { getMe, logout, refreshSession, type Tokens } from '../api/generated';
import { createClient, type Client } from '../api/generated/client';
import { tokenStore, type SessionTokens } from './tokenStore';

export type SessionState =
  | { status: 'loading' }
  /** `ended` if the server closed the session, not the person. */
  | { status: 'signedOut'; ended: boolean }
  | { status: 'signedIn' };

/** Renews a little early, so the token does not expire on its way to the server. */
const EXPIRY_MARGIN_MS = 30_000;

/** Longer than waking up the server and renewing the session. */
const CHECK_TIMEOUT_MS = 150_000;

const REFRESH_TOKEN = /^cdg_rt_[A-Za-z0-9_-]{43}$/;

interface Renewal {
  from: SessionTokens;
  /** Null if the session goes on without new tokens, or if it ended. */
  result: Promise<SessionTokens | null>;
}

/** Keeps the session of the person. The screens only see its state. */
export class Session {
  /** Sends the access token, and renews the session when needed. */
  readonly client: Client;

  private state: SessionState = { status: 'loading' };
  private tokens: SessionTokens | null = null;
  private renewal: Renewal | null = null;
  /** Changes with each session, but not when its tokens are renewed. */
  private opening = 0;
  private readonly listeners = new Set<() => void>();

  constructor(private readonly baseUrl: string) {
    this.client = createClient({ baseUrl, fetch: (input) => this.send(input as Request) });
  }

  readonly getState = (): SessionState => this.state;

  readonly subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  /** Reads the session of the phone. */
  async restore(): Promise<void> {
    let tokens = await tokenStore.load();
    if (tokens && tokens.server !== this.baseUrl) {
      // In development, the app can change from one server to another.
      tokens = null;
      await tokenStore.clear();
    }
    if (this.state.status === 'loading') {
      this.tokens = tokens;
      this.setState(tokens ? { status: 'signedIn' } : { status: 'signedOut', ended: false });
    }
  }

  /** Returns false if the response does not hold valid tokens. */
  async start(response: Tokens, requestedAt: number): Promise<boolean> {
    const tokens = this.toSessionTokens(response, requestedAt);
    if (!tokens) {
      return false;
    }
    this.opening += 1;
    this.tokens = tokens;
    await tokenStore.save(tokens);
    this.setState({ status: 'signedIn' });
    return true;
  }

  /** Asks the server whether the session is still open. Without an answer, the session stays. */
  async check(): Promise<void> {
    if (this.tokens) {
      await callApi((signal) => getMe({ client: this.client, signal }), CHECK_TIMEOUT_MS);
    }
  }

  /** Signs out on the phone first, so it also works without network. */
  async signOut(): Promise<void> {
    const { tokens, renewal } = this;
    await this.forget(false);
    if (tokens) {
      void this.closeOnServer(tokens, renewal);
    }
  }

  private async closeOnServer(tokens: SessionTokens, renewal: Renewal | null): Promise<void> {
    // A renewal that was already on its way replaces the tokens, and the server only knows the new ones.
    let current = (await renewal?.result) ?? tokens;
    if (this.expired(current)) {
      current = (await this.requestRenewal(current)).tokens ?? current;
    }
    const { accessToken } = current;
    await callApi((signal) =>
      logout({
        client: createClient({ baseUrl: this.baseUrl }),
        headers: { Authorization: `Bearer ${accessToken}` },
        signal,
      }),
    );
  }

  private async send(request: Request): Promise<Response> {
    const { opening } = this;
    let tokens = this.tokens;
    if (tokens && this.expired(tokens)) {
      tokens = await this.renew(tokens);
    }
    if (!tokens || !this.isOpen(opening)) {
      throw new Error('There is no valid session');
    }
    const response = await fetch(authorized(request.clone(), tokens));
    if (response.status !== 401) {
      return response;
    }
    const renewed = this.isOpen(opening) ? await this.renew(tokens) : null;
    // Never repeats the request of one account with the tokens of the next one.
    return renewed && this.isOpen(opening) ? fetch(authorized(request, renewed)) : response;
  }

  private isOpen(opening: number): boolean {
    return this.tokens !== null && this.opening === opening;
  }

  /**
   * Trades the tokens for new ones, once: a second request with the same refresh token would look
   * like a theft and close the session.
   */
  private renew(used: SessionTokens): Promise<SessionTokens | null> {
    if (this.tokens && this.tokens !== used) {
      // Another request renewed them while this one was waiting for its answer.
      return Promise.resolve(this.tokens);
    }
    if (!this.tokens) {
      return Promise.resolve(null);
    }
    if (this.renewal?.from !== used) {
      const renewal: Renewal = {
        from: used,
        result: this.renewOnce(used).finally(() => {
          if (this.renewal === renewal) {
            this.renewal = null;
          }
        }),
      };
      this.renewal = renewal;
    }
    return this.renewal.result;
  }

  private async renewOnce(used: SessionTokens): Promise<SessionTokens | null> {
    const { tokens, rejected } = await this.requestRenewal(used);
    if (this.tokens !== used) {
      // The person signed out in the meantime. Only the closing on the server uses the result.
      return tokens;
    }
    if (tokens) {
      this.tokens = tokens;
      await tokenStore.save(tokens);
    } else if (rejected) {
      await this.forget(true);
    }
    return tokens;
  }

  private async requestRenewal(
    used: SessionTokens,
  ): Promise<{ tokens: SessionTokens | null; rejected: boolean }> {
    // Waits for a server that is asleep before spending the token, because a lost answer ends the session.
    if ((await checkHealth(this.baseUrl, new AbortController().signal)) !== 'available') {
      return { tokens: null, rejected: false };
    }
    const requestedAt = Date.now();
    const result = await callApi((signal) =>
      refreshSession({
        client: createClient({ baseUrl: this.baseUrl }),
        body: { refreshToken: used.refreshToken },
        signal,
      }),
    );
    return {
      tokens: result.kind === 'ok' ? this.toSessionTokens(result.data, requestedAt) : null,
      rejected: result.kind === 'error' && result.status === 401,
    };
  }

  private toSessionTokens(tokens: Tokens, requestedAt: number): SessionTokens | null {
    const { accessToken, refreshToken, expiresIn } = tokens;
    return accessToken && REFRESH_TOKEN.test(refreshToken ?? '') && expiresIn > 0
      ? { accessToken, refreshToken, expiresAt: requestedAt + expiresIn * 1000, server: this.baseUrl }
      : null;
  }

  private expired({ expiresAt }: SessionTokens): boolean {
    return Date.now() >= expiresAt - EXPIRY_MARGIN_MS;
  }

  private async forget(ended: boolean): Promise<void> {
    this.tokens = null;
    await tokenStore.clear();
    if (!this.tokens) {
      this.setState({ status: 'signedOut', ended });
    }
  }

  private setState(state: SessionState): void {
    this.state = state;
    this.listeners.forEach((listener) => listener());
  }
}

function authorized(request: Request, { accessToken }: SessionTokens): Request {
  request.headers.set('Authorization', `Bearer ${accessToken}`);
  return request;
}
