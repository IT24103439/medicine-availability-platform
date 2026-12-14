/** Public sign-in settings. None of these values is a secret: the app is a public client (no client secret). */
export interface AuthConfig {
  authority: string;
  clientId: string;
  scope: string;
  redirectUri: string;
  postLogoutRedirectUri: string;
}

interface AuthEnv {
  VITE_OIDC_AUTHORITY?: string;
  VITE_OIDC_CLIENT_ID?: string;
  VITE_OIDC_SCOPE?: string;
}

export const CALLBACK_PATH = '/auth/callback';

function isHttpAddress(value: string): boolean {
  try {
    const { protocol } = new URL(value);
    return protocol === 'https:' || protocol === 'http:';
  } catch {
    return false;
  }
}

/**
 * Returns the settings, or null when sign-in is not configured. Without them the public pages
 * keep working and the sign-in control is hidden.
 */
export function readAuthConfig(env: AuthEnv, origin: string): AuthConfig | null {
  const authority = env.VITE_OIDC_AUTHORITY?.trim();
  const clientId = env.VITE_OIDC_CLIENT_ID?.trim();
  if (!authority || !clientId || !isHttpAddress(authority)) {
    return null;
  }
  return {
    authority,
    clientId,
    // Only the subject is needed, so no profile or email is requested.
    scope: env.VITE_OIDC_SCOPE?.trim() || 'openid',
    redirectUri: `${origin}${CALLBACK_PATH}`,
    postLogoutRedirectUri: `${origin}/`,
  };
}
