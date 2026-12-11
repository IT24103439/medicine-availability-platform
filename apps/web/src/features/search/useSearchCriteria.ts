import { useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router';
import type { SearchCriteria } from './searchApi';

/** The search lives in the address bar, so results can be shared, bookmarked and reached with Back. */
export function useSearchCriteria() {
  const [params, setParams] = useSearchParams();

  const criteria = useMemo<SearchCriteria>(() => {
    const page = Number.parseInt(params.get('page') ?? '0', 10);
    return {
      medicine: (params.get('medicine') ?? '').trim(),
      location: (params.get('location') ?? '').trim(),
      page: Number.isFinite(page) && page > 0 ? page : 0,
    };
  }, [params]);

  const setCriteria = useCallback(
    (next: SearchCriteria) => {
      const nextParams = new URLSearchParams();
      nextParams.set('medicine', next.medicine);
      if (next.location) {
        nextParams.set('location', next.location);
      }
      if (next.page > 0) {
        nextParams.set('page', String(next.page));
      }
      setParams(nextParams);
    },
    [setParams],
  );

  return { criteria, setCriteria };
}
