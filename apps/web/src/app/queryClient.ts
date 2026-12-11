import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '../shared/api/client';

const MAX_TEMPORARY_RETRIES = 6;

/**
 * Retries only failures that look like the server waking up (network errors, 502, 503, 504).
 * Six retries with a growing delay cover roughly a minute, which is how long a cold start can take.
 */
export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 60_000,
        refetchOnWindowFocus: false,
        retry: (failureCount, error) =>
          error instanceof ApiError && error.isTemporary && failureCount < MAX_TEMPORARY_RETRIES,
        retryDelay: (attempt) => Math.min(2000 * 2 ** attempt, 15_000),
      },
      mutations: {
        retry: false,
      },
    },
  });
}
