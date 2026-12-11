/** Public availability status as returned by the API. Quantities are never part of it. */
export type PublicStatus = 'AVAILABLE' | 'UNAVAILABLE' | 'UNKNOWN';

/**
 * Matches the server default. The server decides the public status; this value is only
 * used to draw how much of the freshness window has passed.
 */
export const FRESHNESS_WINDOW_HOURS = 72;

const HOUR_MS = 60 * 60 * 1000;

export function hoursSince(isoTime: string, now: Date = new Date()): number {
  return Math.max(0, (now.getTime() - new Date(isoTime).getTime()) / HOUR_MS);
}

/** Share of the freshness window already used, from 0 (just confirmed) to 1 (expired). */
export function freshnessUsed(isoTime: string, now: Date = new Date()): number {
  return Math.min(1, hoursSince(isoTime, now) / FRESHNESS_WINDOW_HOURS);
}

export function describeConfirmation(isoTime: string | null, now: Date = new Date()): string {
  if (isoTime === null) {
    return 'Never confirmed';
  }
  const hours = hoursSince(isoTime, now);
  if (hours < 1) {
    const minutes = Math.floor(hours * 60);
    return minutes <= 1 ? 'Confirmed just now' : `Confirmed ${minutes} minutes ago`;
  }
  if (hours < 48) {
    const whole = Math.floor(hours);
    return `Confirmed ${whole} ${whole === 1 ? 'hour' : 'hours'} ago`;
  }
  return `Confirmed ${Math.floor(hours / 24)} days ago`;
}

export function formatConfirmedAt(isoTime: string): string {
  return new Intl.DateTimeFormat('en-LK', {
    day: 'numeric',
    month: 'short',
    hour: 'numeric',
    minute: '2-digit',
  }).format(new Date(isoTime));
}

export function formatMedicine(name: string, strength: string | null, dosageForm: string | null): string {
  return [name, strength, dosageForm].filter(Boolean).join(' ');
}
