import { useCallback } from 'react';
import { ApiError } from '../../shared/api/client';
import { useAuth } from './useAuth';

/**
 * Returns a function that gives the current access token, or fails with a 401 error when there is
 * no valid sign-in, so the page can ask the person to sign in again.
 */
export function useAccessToken(): () => Promise<string> {
  const { getAccessToken } = useAuth();
  return useCallback(async () => {
    const token = await getAccessToken();
    if (!token) {
      throw new ApiError(401, 'UNAUTHENTICATED', 'The sign-in has expired.');
    }
    return token;
  }, [getAccessToken]);
}
