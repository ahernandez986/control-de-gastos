import { Alert } from 'react-native';

/** Asks before an action. `destructive` is only for what cannot be undone. */
export function confirm(title: string, detail: string, label: string, action: () => void, destructive = false) {
  Alert.alert(title, detail, [
    { text: 'Cancelar', style: 'cancel' },
    { text: label, style: destructive ? 'destructive' : 'default', onPress: action },
  ]);
}
