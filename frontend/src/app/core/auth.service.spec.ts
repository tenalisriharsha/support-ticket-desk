import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from './api-config';
import { AuthService } from './auth.service';
import { UserSummary } from './models';

const ME: UserSummary = { id: 1, email: 'agent@test.local', fullName: 'Agent One', role: 'AGENT' };

describe('AuthService', () => {
  let httpMock: HttpTestingController;

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('starts unauthenticated with no stored session', async () => {
    const auth = TestBed.inject(AuthService);
    await auth.ensureInitialized();

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.currentUser()).toBeNull();
    expect(auth.authHeader()).toBeNull();
  });

  it('login succeeds, stores the session and exposes the current user', async () => {
    const auth = TestBed.inject(AuthService);
    await auth.ensureInitialized();

    const loginPromise = auth.login('agent@test.local', 'secret');
    httpMock.expectOne(`${API_BASE_URL}/api/me`).flush(ME);
    const user = await loginPromise;

    expect(user).toEqual(ME);
    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.currentUser()).toEqual(ME);
    expect(auth.authHeader()).toBe('Basic ' + btoa('agent@test.local:secret'));
    expect(JSON.parse(sessionStorage.getItem('support-desk.auth')!)).toEqual({
      email: 'agent@test.local',
      password: 'secret',
    });
  });

  it('login failure clears credentials and rejects', async () => {
    const auth = TestBed.inject(AuthService);
    await auth.ensureInitialized();

    const loginPromise = auth.login('agent@test.local', 'wrong');
    httpMock.expectOne(`${API_BASE_URL}/api/me`).flush('Unauthorized', { status: 401, statusText: 'Unauthorized' });

    await expect(loginPromise).rejects.toBeTruthy();
    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.currentUser()).toBeNull();
    expect(sessionStorage.getItem('support-desk.auth')).toBeNull();
  });

  it('logout clears the session and current user', async () => {
    const auth = TestBed.inject(AuthService);
    await auth.ensureInitialized();

    const loginPromise = auth.login('agent@test.local', 'secret');
    httpMock.expectOne(`${API_BASE_URL}/api/me`).flush(ME);
    await loginPromise;

    auth.logout();

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.currentUser()).toBeNull();
    expect(sessionStorage.getItem('support-desk.auth')).toBeNull();
  });

  it('restores a previously stored session on startup and re-validates it', async () => {
    sessionStorage.setItem(
      'support-desk.auth',
      JSON.stringify({ email: 'agent@test.local', password: 'secret' }),
    );

    const auth = TestBed.inject(AuthService);
    const readyPromise = auth.ensureInitialized();
    // The constructor defers the /api/me revalidation call to a microtask (see the comment in
    // auth.service.ts), so let the microtask queue drain before expecting the request.
    await new Promise((resolve) => setTimeout(resolve, 0));
    httpMock.expectOne(`${API_BASE_URL}/api/me`).flush(ME);
    await readyPromise;

    expect(auth.isAuthenticated()).toBe(true);
    expect(auth.currentUser()).toEqual(ME);
  });

  it('logs out automatically when a stored session is no longer valid', async () => {
    sessionStorage.setItem(
      'support-desk.auth',
      JSON.stringify({ email: 'agent@test.local', password: 'stale' }),
    );

    const auth = TestBed.inject(AuthService);
    const readyPromise = auth.ensureInitialized();
    await new Promise((resolve) => setTimeout(resolve, 0));
    httpMock
      .expectOne(`${API_BASE_URL}/api/me`)
      .flush('Unauthorized', { status: 401, statusText: 'Unauthorized' });
    await readyPromise;

    expect(auth.isAuthenticated()).toBe(false);
    expect(auth.currentUser()).toBeNull();
    expect(sessionStorage.getItem('support-desk.auth')).toBeNull();
  });
});
