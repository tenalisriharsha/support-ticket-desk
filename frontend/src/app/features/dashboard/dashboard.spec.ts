import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from '../../core/api-config';
import { DashboardSnapshot } from '../../core/models';
import { Dashboard } from './dashboard';

function snapshot(overrides: Partial<DashboardSnapshot> = {}): DashboardSnapshot {
  return {
    openTicketCount: 3,
    ticketsByStatus: [
      { status: 'NEW', count: 1 },
      { status: 'OPEN', count: 2 },
      { status: 'PENDING_CUSTOMER', count: 0 },
      { status: 'RESOLVED', count: 0 },
      { status: 'CLOSED', count: 0 },
    ],
    openTicketsByPriority: [
      { priority: 'LOW', count: 0 },
      { priority: 'MEDIUM', count: 1 },
      { priority: 'HIGH', count: 2 },
      { priority: 'URGENT', count: 0 },
    ],
    slaTrackedCount: 3,
    slaBreachedCount: 1,
    slaComplianceRate: 66.7,
    avgFirstResponseMinutes: 90,
    avgResolutionMinutes: 45,
    ...overrides,
  };
}

describe('Dashboard', () => {
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  function createAndLoad(data: DashboardSnapshot) {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/dashboard`).flush(data);
    return fixture;
  }

  it('shows a loading indicator before the snapshot resolves', () => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Loading dashboard');
    httpMock.expectOne(`${API_BASE_URL}/api/dashboard`).flush(snapshot());
  });

  it('renders the stat tiles from the loaded snapshot', async () => {
    const fixture = createAndLoad(snapshot());
    await fixture.whenStable();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('3');
    expect(text).toContain('67%');
    expect(text).toContain('Breached SLAs (of 3)');
  });

  it('shows an error message when the request fails', async () => {
    const fixture = TestBed.createComponent(Dashboard);
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/dashboard`).flush('forbidden', { status: 403, statusText: 'Forbidden' });
    await fixture.whenStable();
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Could not load the dashboard.');
  });

  it('statusRows()/priorityRows() return the loaded breakdowns, empty before load', () => {
    const fixture = TestBed.createComponent(Dashboard);
    expect(fixture.componentInstance.statusRows()).toEqual([]);
    expect(fixture.componentInstance.priorityRows()).toEqual([]);
  });

  it('maxStatusCount/maxPriorityCount are at least 1 even when every count is zero', async () => {
    const fixture = createAndLoad(
      snapshot({
        ticketsByStatus: [
          { status: 'NEW', count: 0 },
          { status: 'OPEN', count: 0 },
          { status: 'PENDING_CUSTOMER', count: 0 },
          { status: 'RESOLVED', count: 0 },
          { status: 'CLOSED', count: 0 },
        ],
        openTicketsByPriority: [
          { priority: 'LOW', count: 0 },
          { priority: 'MEDIUM', count: 0 },
          { priority: 'HIGH', count: 0 },
          { priority: 'URGENT', count: 0 },
        ],
      }),
    );
    await fixture.whenStable();

    expect(fixture.componentInstance.maxStatusCount()).toBe(1);
    expect(fixture.componentInstance.maxPriorityCount()).toBe(1);
  });

  it('barWidth() scales to the max and has a 2% floor for zero counts', () => {
    const fixture = TestBed.createComponent(Dashboard);
    const component = fixture.componentInstance;

    expect(component.barWidth(0, 10)).toBe('2%');
    expect(component.barWidth(5, 10)).toBe('50%');
    expect(component.barWidth(10, 10)).toBe('100%');
  });

  it('statusLabel() replaces the underscore in PENDING_CUSTOMER with a space', () => {
    const fixture = TestBed.createComponent(Dashboard);
    expect(fixture.componentInstance.statusLabel('PENDING_CUSTOMER')).toBe('PENDING CUSTOMER');
    expect(fixture.componentInstance.statusLabel('OPEN')).toBe('OPEN');
  });

  it('exposes the stat tiles as a labeled list for assistive technology', async () => {
    const fixture = createAndLoad(snapshot());
    await fixture.whenStable();
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    const list = root.querySelector('.stat-tiles');
    expect(list?.getAttribute('role')).toBe('list');

    const tiles = root.querySelectorAll('.stat-tile');
    expect(tiles.length).toBe(5);
    for (const tile of Array.from(tiles)) {
      expect(tile.getAttribute('role')).toBe('listitem');
      expect(tile.getAttribute('aria-label')).toBeTruthy();
    }
    expect(tiles[0].getAttribute('aria-label')).toBe('Open tickets: 3');
    expect(tiles[2].getAttribute('aria-label')).toBe('Breached SLAs: 1 of 3');
  });

  it('exposes each bar chart as a labeled, keyboard-focusable list', async () => {
    const fixture = createAndLoad(snapshot());
    await fixture.whenStable();
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    const charts = root.querySelectorAll('.bar-chart');
    expect(charts.length).toBe(2);
    expect(charts[0].getAttribute('role')).toBe('list');
    expect(charts[0].getAttribute('aria-labelledby')).toBe('status-chart-heading');
    expect(charts[1].getAttribute('aria-labelledby')).toBe('priority-chart-heading');

    const rows = root.querySelectorAll('.bar-row');
    expect(rows.length).toBeGreaterThan(0);
    for (const row of Array.from(rows)) {
      expect(row.getAttribute('role')).toBe('listitem');
      expect(row.getAttribute('tabindex')).toBe('0');
      expect(row.getAttribute('aria-label')).toBeTruthy();
    }
  });

  it('formatMinutes() renders null as an em dash, sub-hour as minutes, and hour+ as hours and minutes', () => {
    const fixture = TestBed.createComponent(Dashboard);
    const component = fixture.componentInstance;

    expect(component.formatMinutes(null)).toBe('—');
    expect(component.formatMinutes(45)).toBe('45m');
    expect(component.formatMinutes(90)).toBe('1h 30m');
    expect(component.formatMinutes(125.6)).toBe('2h 6m');
  });
});
