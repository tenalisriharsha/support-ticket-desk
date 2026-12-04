import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth.service';
import { Login } from './login';

describe('Login', () => {
  let navigateByUrl: ReturnType<typeof vi.fn>;
  let login: ReturnType<typeof vi.fn>;
  let returnUrl: string | null;

  beforeEach(() => {
    navigateByUrl = vi.fn().mockResolvedValue(true);
    login = vi.fn();
    returnUrl = null;

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { login } },
        { provide: Router, useValue: { navigateByUrl } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { queryParamMap: { get: () => returnUrl } } },
        },
      ],
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('does not attempt to log in while the form is empty/invalid', async () => {
    const fixture = TestBed.createComponent(Login);
    fixture.detectChanges();

    await fixture.componentInstance.submit();

    expect(login).not.toHaveBeenCalled();
  });

  it('logs in with the entered credentials and navigates to /tickets by default', async () => {
    login.mockResolvedValue({ id: 1, email: 'agent@test.local', fullName: 'Agent', role: 'AGENT' });
    const fixture = TestBed.createComponent(Login);
    const component = fixture.componentInstance;
    component.model.set({ email: 'agent@test.local', password: 'secret' });
    fixture.detectChanges();

    await component.submit();

    expect(login).toHaveBeenCalledWith('agent@test.local', 'secret');
    expect(navigateByUrl).toHaveBeenCalledWith('/tickets');
    expect(component.errorMessage()).toBeNull();
    expect(component.submitting()).toBe(false);
  });

  it('navigates to the returnUrl query parameter when present', async () => {
    returnUrl = '/tickets/42';
    login.mockResolvedValue({ id: 1, email: 'agent@test.local', fullName: 'Agent', role: 'AGENT' });
    const fixture = TestBed.createComponent(Login);
    const component = fixture.componentInstance;
    component.model.set({ email: 'agent@test.local', password: 'secret' });
    fixture.detectChanges();

    await component.submit();

    expect(navigateByUrl).toHaveBeenCalledWith('/tickets/42');
  });

  it('shows an error message and stops submitting when login fails', async () => {
    login.mockRejectedValue(new Error('unauthorized'));
    const fixture = TestBed.createComponent(Login);
    const component = fixture.componentInstance;
    component.model.set({ email: 'agent@test.local', password: 'wrong' });
    fixture.detectChanges();

    await component.submit();

    expect(component.errorMessage()).toBe('Invalid email or password.');
    expect(component.submitting()).toBe(false);
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  it('renders the error message in the template after a failed login', async () => {
    login.mockRejectedValue(new Error('unauthorized'));
    const fixture = TestBed.createComponent(Login);
    const component = fixture.componentInstance;
    component.model.set({ email: 'agent@test.local', password: 'wrong' });
    fixture.detectChanges();

    await component.submit();
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Invalid email or password.');
  });
});
