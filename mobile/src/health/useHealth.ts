import { useCallback, useEffect, useState } from 'react';

import { getBaseUrl } from '../api/baseUrl';
import { checkHealth, type HealthResult } from '../api/checkHealth';

export type HealthState = 'loading' | 'slow' | 'unconfigured' | HealthResult;

const SLOW_AFTER_MS = 5_000;

export function useHealth(): { state: HealthState; retry: () => void } {
  const [baseUrl] = useState(getBaseUrl);
  const [attempt, setAttempt] = useState(0);
  const [state, setState] = useState<HealthState>(baseUrl ? 'loading' : 'unconfigured');

  useEffect(() => {
    if (!baseUrl) {
      return;
    }
    const cancellation = new AbortController();
    const slow = setTimeout(() => setState('slow'), SLOW_AFTER_MS);
    void checkHealth(baseUrl, cancellation.signal).then((result) => {
      clearTimeout(slow);
      if (!cancellation.signal.aborted) {
        setState(result);
      }
    });
    return () => {
      clearTimeout(slow);
      cancellation.abort();
    };
  }, [baseUrl, attempt]);

  const retry = useCallback(() => {
    setState('loading');
    setAttempt((current) => current + 1);
  }, []);

  return { state, retry };
}
