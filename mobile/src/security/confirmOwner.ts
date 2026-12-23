import { SecurityLevel, authenticateAsync, getEnrolledLevelAsync } from 'expo-local-authentication';

/** What iOS answers when nobody failed: the person or the system closed the question. */
const CLOSED = ['user_cancel', 'system_cancel', 'app_cancel'];

/**
 * Asks for the passcode of the device, before an action that whoever finds the phone unlocked should
 * not do. Only the phone checks it, so it does not stop someone with a stolen token (docs/threat-model.md).
 * Expo Go does not offer Face ID. A device without a passcode has nothing to ask, and blocking it
 * would leave its owner unable to throw an intruder out.
 */
export async function confirmOwner(): Promise<'confirmed' | 'cancelled' | 'failed'> {
  try {
    if ((await getEnrolledLevelAsync()) === SecurityLevel.NONE) {
      return 'confirmed';
    }
    const result = await authenticateAsync({
      promptMessage: 'Confirma que eres tú para cerrar sesiones.',
      cancelLabel: 'Cancelar',
    });
    if (result.success) {
      return 'confirmed';
    }
    return CLOSED.includes(result.error) ? 'cancelled' : 'failed';
  } catch {
    return 'failed';
  }
}
