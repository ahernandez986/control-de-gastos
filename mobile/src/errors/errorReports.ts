import * as Sentry from '@sentry/react-native';
import Constants from 'expo-constants';

import type { Session, SessionState } from '../session/session';
import { cleanEvent } from './cleanEvent';

/** The first version of the privacy notice that names Sentry. */
const NOTICE_WITH_SENTRY = 4;

/** The same error is sent once in this time, so a loop cannot use up the free quota. */
const PAUSE_MS = 60 * 60 * 1000;

interface Settings {
  /** Where the errors are sent. Without it, nothing is. */
  dsn: string | undefined;
  /** Throws an invented error once, only to check that the alert arrives. */
  testAlert: boolean;
  production: boolean;
}

class TestAlertError extends Error {
  override readonly name = 'TestAlertError';
}

/** Only for a person known to have accepted a notice that names Sentry, and never in the demo. */
export function mayReport(state: SessionState): boolean {
  return (
    state.status === 'signedIn' &&
    !state.demo &&
    state.profile?.demo === false &&
    Number(state.profile.privacyNotice?.version) >= NOTICE_WITH_SENTRY
  );
}

/** The library follows the causes without a limit, so it would never finish. */
function isItsOwnCause(error: unknown): boolean {
  const seen = new Set<unknown>();
  for (let cause = error; cause instanceof Error; cause = cause.cause) {
    if (seen.has(cause)) {
      return true;
    }
    seen.add(cause);
  }
  return false;
}

/** Sends the unexpected errors of the app to Sentry (ADR 0015). */
export function startErrorReports(session: Session, { dsn, testAlert, production }: Settings): void {
  if (!dsn) {
    return;
  }
  const sent = new Map<string, number>();
  /** The events that beforeSend let out. */
  const approved = new Set<string | undefined>();
  Sentry.init({
    dsn,
    release: Constants.expoConfig?.version,
    environment: production ? 'production' : 'local',
    // Expo Go does not have the native part.
    enableNative: false,
    sendDefaultPii: false,
    sendClientReports: false,
    // By default it also collects touches, requests, console messages and data of the phone.
    defaultIntegrations: false,
    integrations: [
      {
        // Before any other, so it decides when the error happens and not when its lines are translated.
        name: 'Permission',
        processEvent(event, hint) {
          if (!mayReport(session.getState())) {
            return null;
          }
          if (isItsOwnCause(hint.originalException)) {
            hint.originalException = undefined;
          }
          return event;
        },
      },
      Sentry.reactNativeErrorHandlersIntegration({ patchGlobalPromise: false }),
      // Metro translates the lines of the bundle to the ones of the code.
      ...(__DEV__ ? [Sentry.debugSymbolicatorIntegration()] : []),
    ],
    beforeSend(event) {
      // Again: the person may have signed out in the meantime.
      if (!mayReport(session.getState())) {
        return null;
      }
      const clean = cleanEvent(event);
      const place = JSON.stringify(
        clean.exception?.values?.map(({ type, stacktrace }) => [type, stacktrace?.frames?.at(-1)]),
      );
      const now = Date.now();
      if (now - (sent.get(place) ?? -Infinity) < PAUSE_MS) {
        return null;
      }
      sent.set(place, now);
      approved.add(clean.event_id);
      return clean;
    },
  });
  // The library also reports its own failures, with their message and without asking beforeSend or anyone else.
  Sentry.getClient()?.on('beforeEnvelope', ([header, items]) => {
    items.length = approved.delete(header.event_id as string | undefined) ? 1 : 0;
  });
  if (testAlert) {
    const stop = session.subscribe(() => {
      if (mayReport(session.getState())) {
        stop();
        // Outside React, so it follows the same path as a real error.
        setTimeout(() => {
          throw new TestAlertError();
        });
      }
    });
  }
}

/** For errors that never reach the global handler. */
export function reportError(error: unknown): void {
  try {
    Sentry.captureException(error);
  } catch {
    // Reporting an error must never hide it with another one.
  }
}
