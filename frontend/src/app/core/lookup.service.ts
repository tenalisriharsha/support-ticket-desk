import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from './api-config';
import { Category, Team, UserSummary } from './models';

@Injectable({ providedIn: 'root' })
export class LookupService {
  private readonly http = inject(HttpClient);

  categories(): Promise<Category[]> {
    return firstValueFrom(this.http.get<Category[]>(`${API_BASE_URL}/api/categories`));
  }

  teams(): Promise<Team[]> {
    return firstValueFrom(this.http.get<Team[]>(`${API_BASE_URL}/api/teams`));
  }

  agents(): Promise<UserSummary[]> {
    return firstValueFrom(this.http.get<UserSummary[]>(`${API_BASE_URL}/api/agents`));
  }
}
