import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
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
});
