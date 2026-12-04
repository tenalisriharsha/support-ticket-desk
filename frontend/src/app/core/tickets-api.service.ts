import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { API_BASE_URL } from './api-config';
import {
  Comment,
  CommentCreateRequest,
  TicketCreateRequest,
  TicketDetail,
  TicketUpdateRequest,
} from './models';

@Injectable({ providedIn: 'root' })
export class TicketsApiService {
  private readonly http = inject(HttpClient);

  create(request: TicketCreateRequest): Promise<TicketDetail> {
    return firstValueFrom(this.http.post<TicketDetail>(`${API_BASE_URL}/api/tickets`, request));
  }

  update(id: number, request: TicketUpdateRequest): Promise<TicketDetail> {
    return firstValueFrom(this.http.put<TicketDetail>(`${API_BASE_URL}/api/tickets/${id}`, request));
  }

  addComment(ticketId: number, request: CommentCreateRequest): Promise<Comment> {
    return firstValueFrom(
      this.http.post<Comment>(`${API_BASE_URL}/api/tickets/${ticketId}/comments`, request),
    );
  }
}
