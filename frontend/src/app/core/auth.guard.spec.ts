import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it } from 'vitest';
import { authGuard } from './auth.guard';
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
