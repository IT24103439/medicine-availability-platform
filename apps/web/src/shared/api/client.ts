const baseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');

export interface FieldError {
  field: string;
  message: string;
}

/** An API failure described in the shape of RFC 9457 Problem Details. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fieldErrors: FieldError[];

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }

  /** True when this client has sent too many requests and must wait before trying again. */
  get isRateLimited(): boolean {
    return this.status === 429;
  }

  /**
   * True when the server is probably still waking up or unreachable. The hosts sleep when
   * idle, so these failures are worth retrying before showing an error.
   */
  get isTemporary(): boolean {
    return this.status === 0 || this.status === 502 || this.status === 503 || this.status === 504;
  }
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

type QueryValue = string | number | null | undefined;

function buildUrl(path: string, params?: Record<string, QueryValue>): string {
  const url = new URL(`${baseUrl}${path}`, window.location.origin);
  for (const [key, value] of Object.entries(params ?? {})) {
    if (value !== null && value !== undefined && value !== '') {
      url.searchParams.set(key, String(value));
    }
  }
  return url.toString();
}

interface ProblemBody {
  code?: unknown;
  detail?: unknown;
  title?: unknown;
  errors?: unknown;
}

function readFieldErrors(errors: unknown): FieldError[] {
  if (!Array.isArray(errors)) {
    return [];
  }
  return errors.filter(
    (item): item is FieldError =>
      typeof item === 'object' &&
      item !== null &&
      typeof (item as FieldError).field === 'string' &&
      typeof (item as FieldError).message === 'string',
  );
}

async function toApiError(response: Response): Promise<ApiError> {
  let problem: ProblemBody = {};
  try {
    problem = (await response.json()) as ProblemBody;
  } catch {
    // Not every failure has a JSON body, for example a proxy timeout page.
  }
  const code = typeof problem.code === 'string' ? problem.code : `HTTP_${response.status}`;
  const message =
    typeof problem.detail === 'string'
      ? problem.detail
      : typeof problem.title === 'string'
        ? problem.title
        : response.statusText;
  return new ApiError(response.status, code, message, readFieldErrors(problem.errors));
}

async function send(url: string, init: RequestInit): Promise<Response> {
  let response: Response;
  try {
    response = await fetch(url, init);
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw error;
    }
    throw new ApiError(0, 'NETWORK', 'The service could not be reached.');
  }
  if (!response.ok) {
    throw await toApiError(response);
  }
  return response;
}

/**
 * The token is only sent when a call needs it. A public endpoint answers 401 to an expired
 * token, so public calls must not carry one.
 */
function authorization(accessToken?: string): Record<string, string> {
  return accessToken ? { Authorization: `Bearer ${accessToken}` } : {};
}

export async function apiGet<T>(
  path: string,
  params?: Record<string, QueryValue>,
  signal?: AbortSignal,
  accessToken?: string,
): Promise<T> {
  const response = await send(buildUrl(path, params), {
    headers: { Accept: 'application/json', ...authorization(accessToken) },
    signal,
  });
  return (await response.json()) as T;
}

async function sendJson<T>(method: 'POST' | 'PUT', path: string, body: unknown, accessToken?: string): Promise<T> {
  const response = await send(buildUrl(path), {
    method,
    headers: { Accept: 'application/json', 'Content-Type': 'application/json', ...authorization(accessToken) },
    // A decision such as "approve" has no body.
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  return (await response.json()) as T;
}

/** Posts JSON to an endpoint that answers with a body, such as a create that returns the new record. */
export function apiPostJson<T>(path: string, body?: unknown, accessToken?: string): Promise<T> {
  return sendJson<T>('POST', path, body, accessToken);
}

export function apiPutJson<T>(path: string, body: unknown, accessToken?: string): Promise<T> {
  return sendJson<T>('PUT', path, body, accessToken);
}

/** Sends a DELETE to an endpoint that answers with no body. */
export async function apiDelete(path: string, accessToken?: string): Promise<void> {
  await send(buildUrl(path), {
    method: 'DELETE',
    headers: { Accept: 'application/json', ...authorization(accessToken) },
  });
}

export async function apiPost(path: string, body: unknown): Promise<void> {
  await send(buildUrl(path), {
    method: 'POST',
    headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
}
