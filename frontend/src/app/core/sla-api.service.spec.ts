import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { SlaApiService } from './sla-api.service';

describe('SlaApiService', () => {
  let service: SlaApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SlaApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('policies() GETs /api/sla-policies', async () => {
    const promise = service.policies();
    const req = httpMock.expectOne(`${API_BASE_URL}/api/sla-policies`);
    expect(req.request.method).toBe('GET');
    req.flush([{ id: 1, priority: 'LOW', firstResponseMinutes: 240, resolutionMinutes: 2880, warningThresholdPercent: 80, version: 0 }]);

    await expect(promise).resolves.toEqual([
      { id: 1, priority: 'LOW', firstResponseMinutes: 240, resolutionMinutes: 2880, warningThresholdPercent: 80, version: 0 },
    ]);
  });

  it('updatePolicy() PUTs to /api/sla-policies/{priority} with the request body', async () => {
    const request = { firstResponseMinutes: 10, resolutionMinutes: 100, warningThresholdPercent: 70, version: 0 };
    const promise = service.updatePolicy('URGENT', request);

    const req = httpMock.expectOne(`${API_BASE_URL}/api/sla-policies/URGENT`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(request);
    req.flush({ id: 1, priority: 'URGENT', ...request, version: 1 });

    await expect(promise).resolves.toEqual({ id: 1, priority: 'URGENT', ...request, version: 1 });
  });

  it('escalationRules() GETs /api/escalation-rules', async () => {
    const promise = service.escalationRules();
    const req = httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules`);
    expect(req.request.method).toBe('GET');
    req.flush([
      { id: 1, priority: 'LOW', enabled: true, raisePriorityOnBreach: false, reassignToTeamLeadOnBreach: false, notifyTeamLeadOnBreach: false, version: 0 },
    ]);

    await expect(promise).resolves.toEqual([
      { id: 1, priority: 'LOW', enabled: true, raisePriorityOnBreach: false, reassignToTeamLeadOnBreach: false, notifyTeamLeadOnBreach: false, version: 0 },
    ]);
  });

  it('updateEscalationRule() PUTs to /api/escalation-rules/{priority} with the request body', async () => {
    const request = { enabled: true, raisePriorityOnBreach: true, reassignToTeamLeadOnBreach: false, notifyTeamLeadOnBreach: true, version: 0 };
    const promise = service.updateEscalationRule('HIGH', request);

    const req = httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules/HIGH`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(request);
    req.flush({ id: 1, priority: 'HIGH', ...request, version: 1 });

    await expect(promise).resolves.toEqual({ id: 1, priority: 'HIGH', ...request, version: 1 });
  });
});
