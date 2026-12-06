import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { DashboardApiService } from './dashboard-api.service';
import { DashboardSnapshot } from './models';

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
    slaBreachedCount: 0,
    slaComplianceRate: 100,
    avgFirstResponseMinutes: 30,
    avgResolutionMinutes: null,
    ...overrides,
  };
}

describe('DashboardApiService', () => {
  let service: DashboardApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DashboardApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('snapshot() GETs /api/dashboard and resolves with the response body', async () => {
    const promise = service.snapshot();

    const req = httpMock.expectOne(`${API_BASE_URL}/api/dashboard`);
    expect(req.request.method).toBe('GET');
    req.flush(snapshot());

    await expect(promise).resolves.toEqual(snapshot());
  });

  it('snapshot() rejects when the request fails', async () => {
    const promise = service.snapshot();

    const req = httpMock.expectOne(`${API_BASE_URL}/api/dashboard`);
    req.flush('forbidden', { status: 403, statusText: 'Forbidden' });

    await expect(promise).rejects.toBeTruthy();
  });
});
