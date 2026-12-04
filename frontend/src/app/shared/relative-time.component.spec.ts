import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { RelativeTimeComponent } from './relative-time.component';

describe('RelativeTimeComponent', () => {
  beforeEach(() => {
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('renders the initial relative label on init', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:30.000Z'));
    const fixture = TestBed.createComponent(RelativeTimeComponent);
    fixture.componentRef.setInput('date', '2026-01-01T12:00:00.000Z');
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('30s ago');
  });

  it('exposes the raw ISO date as the title attribute', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:30.000Z'));
    const fixture = TestBed.createComponent(RelativeTimeComponent);
    fixture.componentRef.setInput('date', '2026-01-01T12:00:00.000Z');
    fixture.detectChanges();

    const span = (fixture.nativeElement as HTMLElement).querySelector('span');
    expect(span?.getAttribute('title')).toBe('2026-01-01T12:00:00.000Z');
  });

  it('refreshes the label on its own after 30 seconds without new input', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(RelativeTimeComponent);
    fixture.componentRef.setInput('date', '2026-01-01T12:00:00.000Z');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('just now');

    // Fake timers advance both the interval queue and Date.now() together, so this
    // simulates one minute of real time passing without any new input arriving.
    vi.advanceTimersByTime(60_000);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent?.trim()).toBe('1m ago');
  });

  it('stops updating once destroyed', () => {
    vi.setSystemTime(new Date('2026-01-01T12:00:00.000Z'));
    const fixture = TestBed.createComponent(RelativeTimeComponent);
    fixture.componentRef.setInput('date', '2026-01-01T12:00:00.000Z');
    fixture.detectChanges();

    fixture.destroy();

    vi.setSystemTime(new Date('2026-01-01T12:05:00.000Z'));
    // Should not throw even though the interval would otherwise have fired by now.
    expect(() => vi.advanceTimersByTime(300_000)).not.toThrow();
  });
});
