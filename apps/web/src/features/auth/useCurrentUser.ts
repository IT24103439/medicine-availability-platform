import { useQuery } from '@tanstack/react-query';
import { apiGet } from '../../shared/api/client';
import { useAccessToken } from './useAccessToken';
import { useAuth } from './useAuth';

export type Role = 'ADMIN' | 'PHARMACY_STAFF';

interface CurrentUserResponse {
  role?: Role | null;
}

/**
 * The signed-in person's role, used only to choose which links to show. It is `undefined` while
 * unknown and `null` for someone who has not registered. The server checks access on every call.
 */
export function useCurrentUser(): { role: Role | null | undefined; isError: boolean; isPending: boolean } {
  const { status } = useAuth();
  const getToken = useAccessToken();
  const query = useQuery({
    queryKey: ['current-user'],
    enabled: status === 'signedIn',
    queryFn: async ({ signal }) => apiGet<CurrentUserResponse>('/api/v1/me', undefined, signal, await getToken()),
  });
  // After signing out the cached answer must not be used.
  if (status !== 'signedIn') {
    return { role: undefined, isError: false, isPending: false };
  }
  return {
    role: query.data ? (query.data.role ?? null) : undefined,
    isError: query.isError,
    isPending: query.isPending,
  };
}
