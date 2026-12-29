import CircleAlert from 'lucide-react-native/icons/circle-alert';
import Clock from 'lucide-react-native/icons/clock';
import UserRoundX from 'lucide-react-native/icons/user-round-x';

import { CONNECTION_MESSAGES } from '../ui/connectionMessages';
import { waitingTime, type FailureMessage } from '../welcome/failures';
import type { ReauthenticationFailure } from './reauthenticate';

/**
 * Why the identity could not be confirmed.
 * @param unchanged what did not change because of it, as a sentence
 */
export function describeFailure(failure: ReauthenticationFailure, unchanged: string): FailureMessage {
  switch (failure.reason) {
    case 'offline':
    case 'unavailable': {
      const message = CONNECTION_MESSAGES[failure.reason];
      return { ...message, detail: `${message.detail} ${unchanged}`, retry: true };
    }
    case 'unauthorized':
      return {
        icon: UserRoundX,
        title: 'Esa es otra cuenta de Google',
        detail: `Entra con la misma cuenta que usas en la app. ${unchanged}`,
        retry: true,
      };
    case 'expired':
      return {
        icon: Clock,
        title: 'La confirmación venció',
        detail: `Pasó demasiado tiempo desde que entraste con Google. ${unchanged}`,
        retry: true,
      };
    case 'failed':
    // The screen explains it in a banner.
    case 'cancelled':
      return {
        icon: CircleAlert,
        title: 'No pudimos confirmar tu identidad',
        detail: `Algo falló al entrar con Google. ${unchanged}`,
        retry: true,
      };
    case 'tooMany':
      return {
        icon: Clock,
        title: 'Demasiados intentos',
        detail: `Por seguridad, espera ${waitingTime(failure.wait)} antes de intentarlo de nuevo. ${unchanged}`,
        retry: false,
      };
  }
}
