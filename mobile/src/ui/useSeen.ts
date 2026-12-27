import { useCallback, useState } from 'react';

import { useWhileFocused } from './useWhileFocused';

/** Whether the person already left the screen with the message about that transaction. */
export function useSeen(id: string | undefined): boolean {
  const [seen, setSeen] = useState<string>();
  useWhileFocused(useCallback(() => () => setSeen(id), [id]));
  return id !== undefined && seen === id;
}
