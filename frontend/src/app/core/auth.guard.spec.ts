import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it } from 'vitest';
import { authGuard, managerGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('authGuard', () => {
  function runGuard(url: string) {
    return TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
    );
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
      ],
    });
  });

  it('allows navigation once the session is initialized and authenticated', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, isAuthenticated: signal(true) },
    });

    const result = await runGuard('/tickets');

    expect(result).toBe(true);
  });

  it('redirects to /login with a returnUrl when not authenticated', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, isAuthenticated: signal(false) },
    });

    const result = (await runGuard('/tickets/42')) as UrlTree;

    expect(result).toBeInstanceOf(UrlTree);
    expect(result.toString()).toBe('/login?returnUrl=%2Ftickets%2F42');
  });

  it('awaits session initialization before checking authentication', async () => {
    const resolved = signal(false);
    TestBed.overrideProvider(AuthService, {
      useValue: {
        ensureInitialized: () =>
          new Promise<void>((resolve) =>
            setTimeout(() => {
              resolved.set(true);
              resolve();
            }, 0),
          ),
        isAuthenticated: resolved,
      },
    });

    const result = await runGuard('/tickets');

    expect(resolved()).toBe(true);
    expect(result).toBe(true);
  });
});

describe('managerGuard', () => {
  function runGuard() {
    return TestBed.runInInjectionContext(() => managerGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));
  }

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
  });

  it('allows navigation for a manager', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, currentUser: signal({ role: 'MANAGER' }) },
    });

    expect(await runGuard()).toBe(true);
  });

  it('allows navigation for an admin', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, currentUser: signal({ role: 'ADMIN' }) },
    });

    expect(await runGuard()).toBe(true);
  });

  it('redirects a customer to /tickets', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, currentUser: signal({ role: 'CUSTOMER' }) },
    });

    const result = (await runGuard()) as UrlTree;

    expect(result).toBeInstanceOf(UrlTree);
    expect(result.toString()).toBe('/tickets');
  });

  it('redirects an agent to /tickets', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, currentUser: signal({ role: 'AGENT' }) },
    });

    const result = (await runGuard()) as UrlTree;

    expect(result.toString()).toBe('/tickets');
  });

  it('redirects when there is no current user at all', async () => {
    TestBed.overrideProvider(AuthService, {
      useValue: { ensureInitialized: async () => {}, currentUser: signal(null) },
    });

    const result = (await runGuard()) as UrlTree;

    expect(result.toString()).toBe('/tickets');
  });
});
