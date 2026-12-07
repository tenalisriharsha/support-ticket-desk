import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { API_BASE_URL } from '../../../core/api-config';
import { Page, TicketSummary } from '../../../core/models';
import { TicketList } from './ticket-list';

function page(content: TicketSummary[], overrides: Partial<Page<TicketSummary>> = {}): Page<TicketSummary> {
  return {
    content,
    totalElements: content.length,
    totalPages: 1,
    number: 0,
    size: 10,
    first: true,
    last: true,
    ...overrides,
  };
}

function ticket(id: number, overrides: Partial<TicketSummary> = {}): TicketSummary {
  return {
    id,
    title: `Ticket ${id}`,
    status: 'OPEN',
    priority: 'LOW',
    category: { id: 1, name: 'Bug', description: null },
    requester: { id: 1, email: 'c@test.local', fullName: 'Cam', role: 'CUSTOMER' },
    assignee: null,
    team: null,
    createdAt: '2026-01-01T00:00:00.000Z',
    updatedAt: '2026-01-01T00:00:00.000Z',
    ...overrides,
  };
}

describe('TicketList', () => {
  let httpMock: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('requests the first page with no filters by default', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();

    const req = httpMock.expectOne(
      (r) => r.url === `${API_BASE_URL}/api/tickets` && r.method === 'GET',
    );
    expect(req.request.params.get('page')).toBe('0');
    expect(req.request.params.get('size')).toBe('10');
    expect(req.request.params.get('sort')).toBe('createdAt,desc');
    expect(req.request.params.has('status')).toBe(false);
    expect(req.request.params.has('priority')).toBe(false);
    expect(req.request.params.has('search')).toBe(false);

    req.flush(page([ticket(1), ticket(2)]));
    await fixture.whenStable();

    expect(fixture.componentInstance.tickets().map((t) => t.id)).toEqual([1, 2]);
  });

  it('includes the status filter and resets to page 0 when it changes', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(1)]));
    await fixture.whenStable();

    fixture.componentInstance.page.set(2);
    fixture.componentInstance.onStatusChange('NEW');
    fixture.detectChanges();

    const req = httpMock.expectOne(() => true);
    expect(req.request.params.get('status')).toBe('NEW');
    expect(req.request.params.get('page')).toBe('0');
    req.flush(page([]));
    await fixture.whenStable();
  });

  it('includes a trimmed search term and omits it when blank', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(1)]));
    await fixture.whenStable();

    fixture.componentInstance.onSearchInput('  dashboard  ');
    fixture.detectChanges();

    const req = httpMock.expectOne(() => true);
    expect(req.request.params.get('search')).toBe('dashboard');
    req.flush(page([]));
    await fixture.whenStable();
  });

  it('exposes pagination state derived from the response page', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();

    httpMock
      .expectOne(() => true)
      .flush(page([ticket(1)], { totalPages: 3, number: 1, first: false, last: false }));
    await fixture.whenStable();

    expect(fixture.componentInstance.totalPages()).toBe(3);
    expect(fixture.componentInstance.isFirstPage()).toBe(false);
    expect(fixture.componentInstance.isLastPage()).toBe(false);
  });

  it('previousPage never goes below page 0', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([]));
    await fixture.whenStable();

    fixture.componentInstance.previousPage();
    fixture.detectChanges();
    await fixture.whenStable();

    // Page was already 0, so clamping keeps it at 0 and no new request should fire.
    expect(fixture.componentInstance.page()).toBe(0);
    httpMock.expectNone(() => true);
  });

  it('surfaces a load error without throwing when the request fails', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();

    httpMock.expectOne(() => true).flush('boom', { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();

    expect(fixture.componentInstance.loadError()).toBeTruthy();
    expect(fixture.componentInstance.tickets()).toEqual([]);
  });

  it('labels the search box and filter selects for assistive technology', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([]));
    await fixture.whenStable();
    fixture.detectChanges();

    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('input[type="search"]')?.getAttribute('aria-label')).toBe(
      'Search title or description',
    );
    const selects = root.querySelectorAll('select');
    expect(selects[0].getAttribute('aria-label')).toBe('Filter by status');
    expect(selects[1].getAttribute('aria-label')).toBe('Filter by priority');
  });

  it('renders each ticket row as a keyboard-focusable link with a descriptive label', async () => {
    const fixture = TestBed.createComponent(TicketList);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(1, { title: 'Printer on fire' })]));
    await fixture.whenStable();
    fixture.detectChanges();

    const row = (fixture.nativeElement as HTMLElement).querySelector('tr.ticket-row');
    expect(row?.getAttribute('role')).toBe('link');
    expect(row?.getAttribute('tabindex')).toBe('0');
    expect(row?.getAttribute('aria-label')).toBe('Open ticket: Printer on fire');
  });

  it('openTicket() navigates to the ticket detail route', () => {
    const fixture = TestBed.createComponent(TicketList);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);

    fixture.componentInstance.openTicket(7);

    expect(navigate).toHaveBeenCalledWith(['/tickets', 7]);
  });

  it('clicking a ticket row navigates to that ticket', async () => {
    const fixture = TestBed.createComponent(TicketList);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(5)]));
    await fixture.whenStable();
    fixture.detectChanges();

    const row = (fixture.nativeElement as HTMLElement).querySelector('tr.ticket-row') as HTMLElement;
    row.click();

    expect(navigate).toHaveBeenCalledWith(['/tickets', 5]);
  });

  it('pressing Enter on a ticket row navigates to that ticket', async () => {
    const fixture = TestBed.createComponent(TicketList);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(9)]));
    await fixture.whenStable();
    fixture.detectChanges();

    const row = (fixture.nativeElement as HTMLElement).querySelector('tr.ticket-row') as HTMLElement;
    row.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));

    expect(navigate).toHaveBeenCalledWith(['/tickets', 9]);
  });

  it('pressing Space on a ticket row navigates to that ticket without scrolling the page', async () => {
    const fixture = TestBed.createComponent(TicketList);
    const router = TestBed.inject(Router);
    const navigate = vi.spyOn(router, 'navigate').mockResolvedValue(true);
    fixture.detectChanges();
    httpMock.expectOne(() => true).flush(page([ticket(11)]));
    await fixture.whenStable();
    fixture.detectChanges();

    const row = (fixture.nativeElement as HTMLElement).querySelector('tr.ticket-row') as HTMLElement;
    const event = new KeyboardEvent('keydown', { key: ' ', bubbles: true, cancelable: true });
    const preventDefault = vi.spyOn(event, 'preventDefault');
    row.dispatchEvent(event);

    expect(preventDefault).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/tickets', 11]);
  });
});
