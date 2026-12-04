import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';

describe('authInterceptor', () => {
  let httpMock: HttpTestingController;
  let http: HttpClient;

  afterEach(() => {
    httpMock.verify();
  });

  function configure(authHeader: string | null) {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { authHeader: signal(authHeader) } },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
    http = TestBed.inject(HttpClient);
  }

  it('adds the Authorization header for requests to the API base URL', () => {
    configure('Basic abc123');

    http.get(`${API_BASE_URL}/api/tickets`).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/api/tickets`);
    expect(req.request.headers.get('Authorization')).toBe('Basic abc123');
    req.flush({});
  });

  it('does not set Authorization when there is no auth header yet', () => {
    configure(null);

    http.get(`${API_BASE_URL}/api/tickets`).subscribe();

    const req = httpMock.expectOne(`${API_BASE_URL}/api/tickets`);
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });

  it('leaves requests to other origins untouched', () => {
    configure('Basic abc123');

    http.get('https://example.test/unrelated').subscribe();

    const req = httpMock.expectOne('https://example.test/unrelated');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({});
  });
});
