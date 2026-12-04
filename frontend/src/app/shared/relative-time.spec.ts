import { describe, expect, it } from 'vitest';
import { formatRelativeTime } from './relative-time';

describe('formatRelativeTime', () => {
  const now = new Date('2026-01-01T12:00:00.000Z');

  it('returns "just now" for timestamps within the last 5 seconds', () => {
    expect(formatRelativeTime('2026-01-01T11:59:56.000Z', now)).toBe('just now');
  });

  it('returns seconds for timestamps under a minute old', () => {
    expect(formatRelativeTime('2026-01-01T11:59:30.000Z', now)).toBe('30s ago');
  });

  it('returns minutes for timestamps under an hour old', () => {
    expect(formatRelativeTime('2026-01-01T11:45:00.000Z', now)).toBe('15m ago');
  });

  it('returns hours for timestamps under a day old', () => {
    expect(formatRelativeTime('2026-01-01T06:00:00.000Z', now)).toBe('6h ago');
  });

  it('returns days for timestamps a day or more old', () => {
    expect(formatRelativeTime('2025-12-29T12:00:00.000Z', now)).toBe('3d ago');
  });

  it('rounds to the nearest unit rather than truncating', () => {
    // 89 seconds -> rounds to 1m rather than reporting seconds or truncating to 1m exactly.
    expect(formatRelativeTime('2026-01-01T11:58:31.000Z', now)).toBe('1m ago');
  });
});
