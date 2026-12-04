import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from './api-config';
import { UserSummary } from './models';

const STORAGE_KEY = 'support-desk.auth';

interface StoredCredentials {
  email: string;
  password: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  private readonly credentials = signal<StoredCredentials | null>(this.readStoredCredentials());
  readonly currentUser = signal<UserSummary | null>(null);

  readonly isAuthenticated = computed(() => this.currentUser() !== null);
  readonly authHeader = computed(() => {
    const creds = this.credentials();
    if (!creds) {
      return null;
    }
    return 'Basic ' + btoa(`${creds.email}:${creds.password}`);
  });

  /**
   * Resolves once the initial session check (restoring credentials from
   * sessionStorage and re-validating them against /api/me) has settled.
   * Route guards must await this before reading isAuthenticated(), since on
   * a full page load currentUser briefly starts out null while that check
   * is still in flight.
   */
  private readonly ready: Promise<void>;

  constructor() {
    // Deferred to a microtask: calling refreshCurrentUser() synchronously here would run
    // the HTTP call (and authInterceptor's inject(AuthService)) before this constructor
    // call has returned, which Angular's DI reports as a circular dependency (NG0200).
    this.ready = this.credentials()
      ? Promise.resolve().then(() => this.refreshCurrentUser())
      : Promise.resolve();
  }

  async ensureInitialized(): Promise<void> {
    await this.ready;
  }

  async login(email: string, password: string): Promise<UserSummary> {
    this.credentials.set({ email, password });
    try {
      const user = await this.fetchMe();
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ email, password }));
      this.currentUser.set(user);
      return user;
    } catch (err) {
      this.credentials.set(null);
      this.currentUser.set(null);
      throw err;
    }
  }

  logout(): void {
    this.credentials.set(null);
    this.currentUser.set(null);
    sessionStorage.removeItem(STORAGE_KEY);
  }

  private async refreshCurrentUser(): Promise<void> {
    try {
      const user = await this.fetchMe();
      this.currentUser.set(user);
    } catch {
      this.logout();
    }
  }

  private fetchMe(): Promise<UserSummary> {
    return firstValueFrom(this.http.get<UserSummary>(`${API_BASE_URL}/api/me`));
  }

  private readStoredCredentials(): StoredCredentials | null {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as StoredCredentials;
    } catch {
      return null;
    }
  }
}
