import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from './api-config';
import { DashboardSnapshot } from './models';

@Injectable({ providedIn: 'root' })
export class DashboardApiService {
  private readonly http = inject(HttpClient);

  snapshot(): Promise<DashboardSnapshot> {
    return firstValueFrom(this.http.get<DashboardSnapshot>(`${API_BASE_URL}/api/dashboard`));
  }
}
