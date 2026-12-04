import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { TicketsApiService } from './tickets-api.service';

describe('TicketsApiService', () => {
  let service: TicketsApiService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(TicketsApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('create() POSTs to /api/tickets with the request body', async () => {
    const request = { title: 'T', description: 'D', priority: 'LOW' as const, categoryId: 3 };
    const promise = service.create(request);

    const req = httpMock.expectOne(`${API_BASE_URL}/api/tickets`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    req.flush({ id: 1 });

    await expect(promise).resolves.toEqual({ id: 1 });
  });

  it('update() PUTs to /api/tickets/{id} with the request body', async () => {
    const request = {
      title: 'T',
      description: 'D',
      status: 'OPEN' as const,
      priority: 'LOW' as const,
      categoryId: 3,
      assigneeId: null,
      teamId: null,
      version: 2,
    };
    const promise = service.update(7, request);

    const req = httpMock.expectOne(`${API_BASE_URL}/api/tickets/7`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual(request);
    req.flush({ id: 7 });

    await expect(promise).resolves.toEqual({ id: 7 });
  });

  it('addComment() POSTs to /api/tickets/{id}/comments with the request body', async () => {
    const request = { body: 'hello', internal: false };
    const promise = service.addComment(7, request);

    const req = httpMock.expectOne(`${API_BASE_URL}/api/tickets/7/comments`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(request);
    req.flush({ id: 1 });

    await expect(promise).resolves.toEqual({ id: 1 });
  });
});
