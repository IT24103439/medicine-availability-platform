import { describeConfirmation, freshnessUsed, formatMedicine } from './availability';

const now = new Date('2026-12-10T12:00:00Z');

function hoursAgo(hours: number): string {
  return new Date(now.getTime() - hours * 60 * 60 * 1000).toISOString();
}

describe('freshnessUsed', () => {
  it('is zero for a confirmation made now', () => {
    expect(freshnessUsed(hoursAgo(0), now)).toBe(0);
  });

  it('is half way at 36 hours', () => {
    expect(freshnessUsed(hoursAgo(36), now)).toBeCloseTo(0.5);
  });

  it('never goes past the full window', () => {
    expect(freshnessUsed(hoursAgo(100), now)).toBe(1);
  });
});

describe('describeConfirmation', () => {
  it('describes a missing confirmation', () => {
    expect(describeConfirmation(null, now)).toBe('Never confirmed');
  });

  it('uses minutes under an hour', () => {
    expect(describeConfirmation(hoursAgo(0.5), now)).toBe('Confirmed 30 minutes ago');
  });

  it('uses singular hour', () => {
    expect(describeConfirmation(hoursAgo(1.2), now)).toBe('Confirmed 1 hour ago');
  });

  it('switches to days after 48 hours', () => {
    expect(describeConfirmation(hoursAgo(73), now)).toBe('Confirmed 3 days ago');
  });
});

describe('formatMedicine', () => {
  it('skips missing parts', () => {
    expect(formatMedicine('Salbutamol', null, 'inhaler')).toBe('Salbutamol inhaler');
  });
});
