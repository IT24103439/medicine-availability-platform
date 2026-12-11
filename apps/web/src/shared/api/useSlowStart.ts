import { useEffect, useState } from 'react';

/**
 * Becomes true when a request has been pending for longer than `delayMs`. The API and the
 * database sleep when idle and can take a minute to wake, so a long wait gets an explanation.
 */
export function useSlowStart(isPending: boolean, delayMs = 5000): boolean {
  const [isSlow, setIsSlow] = useState(false);

  useEffect(() => {
    if (!isPending) {
      return;
    }
    const timer = window.setTimeout(() => setIsSlow(true), delayMs);
    return () => {
      window.clearTimeout(timer);
      setIsSlow(false);
    };
  }, [isPending, delayMs]);

  return isPending && isSlow;
}
