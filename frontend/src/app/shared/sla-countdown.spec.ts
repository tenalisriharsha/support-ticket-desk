import { describe, expect, it } from 'vitest';
import { formatCountdown } from './sla-countdown';

describe('formatCountdown', () => {
  const now = new Date('2026-01-01T12:00:00.000Z');

  it('returns minutes for a due date under an hour away', () => {
    expect(formatCountdown('2026-01-01T12:45:00.000Z', now)).toBe('due in 45m');
  });

  it('returns hours for a due date under a day away', () => {
    expect(formatCountdown('2026-01-01T15:00:00.000Z', now)).toBe('due in 3h');
  });

  it('returns days for a due date a day or more away', () => {
    expect(formatCountdown('2026-01-04T12:00:00.000Z', now)).toBe('due in 3d');
  });

  it('marks a past due date as overdue in minutes', () => {
    expect(formatCountdown('2026-01-01T11:30:00.000Z', now)).toBe('30m overdue');
  });

  it('marks a past due date as overdue in hours', () => {
    expect(formatCountdown('2026-01-01T10:00:00.000Z', now)).toBe('2h overdue');
  });

  it('marks a past due date as overdue in days', () => {
    expect(formatCountdown('2025-12-29T12:00:00.000Z', now)).toBe('3d overdue');
  });

  it('rounds to the nearest minute rather than truncating', () => {
    // 95 seconds away rounds to 2m rather than truncating to 1m.
    expect(formatCountdown('2026-01-01T12:01:35.000Z', now)).toBe('due in 2m');
  });

  it('treats the due date itself as due in 0 minutes rather than overdue', () => {
    expect(formatCountdown('2026-01-01T12:00:00.000Z', now)).toBe('due in 0m');
  });
});
