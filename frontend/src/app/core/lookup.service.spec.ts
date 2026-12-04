import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { LookupService } from './lookup.service';

describe('LookupService', () => {
  let service: LookupService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(LookupService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('categories() GETs /api/categories', async () => {
    const promise = service.categories();
    const req = httpMock.expectOne(`${API_BASE_URL}/api/categories`);
    expect(req.request.method).toBe('GET');
    req.flush([{ id: 1, name: 'Bug', description: null }]);

    await expect(promise).resolves.toEqual([{ id: 1, name: 'Bug', description: null }]);
  });

  it('teams() GETs /api/teams', async () => {
    const promise = service.teams();
    const req = httpMock.expectOne(`${API_BASE_URL}/api/teams`);
    expect(req.request.method).toBe('GET');
    req.flush([{ id: 1, name: 'Platform', description: null }]);

    await expect(promise).resolves.toEqual([{ id: 1, name: 'Platform', description: null }]);
  });

  it('agents() GETs /api/agents', async () => {
    const promise = service.agents();
    const req = httpMock.expectOne(`${API_BASE_URL}/api/agents`);
    expect(req.request.method).toBe('GET');
    req.flush([{ id: 1, email: 'agent@test.local', fullName: 'Agent', role: 'AGENT' }]);

    await expect(promise).resolves.toEqual([
      { id: 1, email: 'agent@test.local', fullName: 'Agent', role: 'AGENT' },
    ]);
  });
});
