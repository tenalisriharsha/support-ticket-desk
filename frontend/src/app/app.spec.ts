import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './app';
import { AuthService } from './core/auth.service';
import { UserSummary } from './core/models';

const AGENT: UserSummary = { id: 1, email: 'agent@test.local', fullName: 'Agent One', role: 'AGENT' };

describe('App', () => {
  let logout: ReturnType<typeof vi.fn>;
  let currentUser: ReturnType<typeof signal<UserSummary | null>>;

  beforeEach(() => {
    logout = vi.fn();
    currentUser = signal<UserSummary | null>(null);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: AuthService, useValue: { logout, currentUser, isAuthenticated: () => currentUser() !== null } },
      ],
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('shows only the brand link when signed out', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Support Ticket Desk');
    expect(text).not.toContain('Sign out');
  });

  it('shows navigation and session info once signed in', () => {
    currentUser.set(AGENT);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Agent One');
    expect(text).toContain('AGENT');
    expect(text).toContain('Sign out');
  });

  it('logout() clears the session and redirects to /login', async () => {
    currentUser.set(AGENT);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const router = TestBed.inject(Router);
    const navigateByUrl = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);

    fixture.componentInstance.logout();

    expect(logout).toHaveBeenCalled();
    expect(navigateByUrl).toHaveBeenCalledWith('/login');
  });
});
