import { useFocusEffect } from 'expo-router';
import { useCallback, useState } from 'react';

/** Whether the person already left the screen with the message about that transaction. */
export function useSeen(id: string | undefined): boolean {
  const [seen, setSeen] = useState<string>();
  useFocusEffect(useCallback(() => () => setSeen(id), [id]));
  return id !== undefined && seen === id;
}
