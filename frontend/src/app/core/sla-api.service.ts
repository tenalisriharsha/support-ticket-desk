import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from './api-config';
import {
  EscalationRule,
  EscalationRuleUpdateRequest,
  SlaPolicy,
  SlaPolicyUpdateRequest,
  TicketPriority,
} from './models';

@Injectable({ providedIn: 'root' })
export class SlaApiService {
  private readonly http = inject(HttpClient);

  policies(): Promise<SlaPolicy[]> {
    return firstValueFrom(this.http.get<SlaPolicy[]>(`${API_BASE_URL}/api/sla-policies`));
  }

  updatePolicy(priority: TicketPriority, request: SlaPolicyUpdateRequest): Promise<SlaPolicy> {
    return firstValueFrom(
      this.http.put<SlaPolicy>(`${API_BASE_URL}/api/sla-policies/${priority}`, request),
    );
  }

  escalationRules(): Promise<EscalationRule[]> {
    return firstValueFrom(this.http.get<EscalationRule[]>(`${API_BASE_URL}/api/escalation-rules`));
  }

  updateEscalationRule(priority: TicketPriority, request: EscalationRuleUpdateRequest): Promise<EscalationRule> {
    return firstValueFrom(
      this.http.put<EscalationRule>(`${API_BASE_URL}/api/escalation-rules/${priority}`, request),
    );
  }
}
