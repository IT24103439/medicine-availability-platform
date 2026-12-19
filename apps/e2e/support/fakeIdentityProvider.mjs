// A minimal OpenID Connect provider for local end-to-end runs. It is not a real identity server:
// it signs in whoever the test names in a cookie and exists so the API can validate real signed tokens.
import { createHash, generateKeyPairSync, randomUUID, sign } from 'node:crypto';
import { createServer } from 'node:http';

const SUBJECT_COOKIE = 'e2e_subject';
const TOKEN_LIFETIME_SECONDS = 3600;

function base64url(input) {
  return Buffer.from(input).toString('base64url');
}

function readCookie(request, name) {
  const header = request.headers.cookie ?? '';
  const match = header.split(';').map((part) => part.trim().split('=')).find(([key]) => key === name);
  return match ? decodeURIComponent(match[1] ?? '') : null;
}

function readBody(request) {
  return new Promise((resolve) => {
    let data = '';
    request.on('data', (chunk) => (data += chunk));
    request.on('end', () => resolve(new URLSearchParams(data)));
  });
}

/**
 * Starts the provider and returns {@code { close }}.
 * @param {{ port: number, clientId: string, appOrigin: string }} options
 */
export function startFakeIdentityProvider({ port, clientId, appOrigin }) {
  const issuer = `http://localhost:${port}`;
  const { privateKey, publicKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const jwk = { ...publicKey.export({ format: 'jwk' }), kid: 'e2e-key', use: 'sig', alg: 'RS256' };
  const codes = new Map();

  function signJwt(header, claims) {
    const signingInput = `${base64url(JSON.stringify({ alg: 'RS256', kid: 'e2e-key', ...header }))}.${base64url(JSON.stringify(claims))}`;
    return `${signingInput}.${sign('RSA-SHA256', Buffer.from(signingInput), privateKey).toString('base64url')}`;
  }

  function metadata() {
    return {
      issuer,
      authorization_endpoint: `${issuer}/authorize`,
      token_endpoint: `${issuer}/token`,
      jwks_uri: `${issuer}/jwks`,
      end_session_endpoint: `${issuer}/logout`,
      response_types_supported: ['code'],
      subject_types_supported: ['public'],
      id_token_signing_alg_values_supported: ['RS256'],
      code_challenge_methods_supported: ['S256'],
    };
  }

  function authorize(url, request, response) {
    const params = url.searchParams;
    const redirectUri = params.get('redirect_uri') ?? '';
    const subject = readCookie(request, SUBJECT_COOKIE);
    const valid =
      params.get('client_id') === clientId &&
      redirectUri.startsWith(`${appOrigin}/`) &&
      params.get('response_type') === 'code' &&
      params.get('code_challenge_method') === 'S256' &&
      params.get('code_challenge');
    if (!valid || !subject) {
      response.writeHead(400, { 'Content-Type': 'text/plain' });
      response.end('Unknown client or no test subject was chosen.');
      return;
    }
    const code = randomUUID();
    codes.set(code, {
      subject,
      redirectUri,
      challenge: params.get('code_challenge'),
      nonce: params.get('nonce'),
    });
    const target = new URL(redirectUri);
    target.searchParams.set('code', code);
    target.searchParams.set('state', params.get('state') ?? '');
    response.writeHead(302, { Location: target.toString() });
    response.end();
  }

  async function token(request, response) {
    const form = await readBody(request);
    const entry = codes.get(form.get('code') ?? '');
    codes.delete(form.get('code') ?? '');
    const challenge = createHash('sha256').update(form.get('code_verifier') ?? '').digest('base64url');
    if (!entry || form.get('redirect_uri') !== entry.redirectUri || challenge !== entry.challenge) {
      response.writeHead(400, { 'Content-Type': 'application/json' });
      response.end(JSON.stringify({ error: 'invalid_grant' }));
      return;
    }
    const issuedAt = Math.floor(Date.now() / 1000);
    const common = { iss: issuer, aud: clientId, sub: entry.subject, iat: issuedAt, exp: issuedAt + TOKEN_LIFETIME_SECONDS };
    response.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
    response.end(
      JSON.stringify({
        token_type: 'Bearer',
        expires_in: TOKEN_LIFETIME_SECONDS,
        // The API accepts the RFC 9068 access token type, as the real provider uses it.
        access_token: signJwt({ typ: 'at+jwt' }, { ...common, jti: randomUUID() }),
        id_token: signJwt({}, { ...common, nonce: entry.nonce }),
        scope: 'openid',
      }),
    );
  }

  const server = createServer((request, response) => {
    const url = new URL(request.url ?? '/', issuer);
    // The app reads the discovery document and exchanges the code from the browser, so it needs CORS.
    response.setHeader('Access-Control-Allow-Origin', appOrigin);
    response.setHeader('Access-Control-Allow-Headers', 'Content-Type');
    if (request.method === 'OPTIONS') {
      response.writeHead(204);
      response.end();
    } else if (url.pathname === '/.well-known/openid-configuration') {
      response.writeHead(200, { 'Content-Type': 'application/json' });
      response.end(JSON.stringify(metadata()));
    } else if (url.pathname === '/jwks') {
      response.writeHead(200, { 'Content-Type': 'application/json' });
      response.end(JSON.stringify({ keys: [jwk] }));
    } else if (url.pathname === '/authorize' && request.method === 'GET') {
      authorize(url, request, response);
    } else if (url.pathname === '/token' && request.method === 'POST') {
      void token(request, response);
    } else if (url.pathname === '/logout') {
      const back = url.searchParams.get('post_logout_redirect_uri');
      response.writeHead(302, { Location: back?.startsWith(`${appOrigin}/`) ? back : appOrigin });
      response.end();
    } else {
      response.writeHead(404);
      response.end();
    }
  });
  server.listen(port, '127.0.0.1');
  return { issuer, close: () => new Promise((resolve) => server.close(resolve)) };
}
