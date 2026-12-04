import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../../core/auth.service';
import { API_BASE_URL } from '../../../core/api-config';
import { LookupService } from '../../../core/lookup.service';
import { TicketDetail, UserSummary } from '../../../core/models';
import { TicketsApiService } from '../../../core/tickets-api.service';
import { TicketDetailPage } from './ticket-detail';

function ticketDetail(overrides: Partial<TicketDetail> = {}): TicketDetail {
  return {
    id: 42,
    title: 'Cannot log in',
    description: 'Login keeps failing',
    status: 'OPEN',
    priority: 'HIGH',
    category: { id: 1, name: 'Account', description: null },
    requester: { id: 1, email: 'c@test.local', fullName: 'Cam', role: 'CUSTOMER' },
    assignee: null,
    team: null,
    createdAt: '2026-01-01T00:00:00.000Z',
    updatedAt: '2026-01-01T00:00:00.000Z',
    version: 0,
    comments: [],
    attachments: [],
    activity: [],
    ...overrides,
  };
}

const CUSTOMER: UserSummary = { id: 1, email: 'c@test.local', fullName: 'Cam', role: 'CUSTOMER' };
const AGENT: UserSummary = { id: 2, email: 'a@test.local', fullName: 'Agent', role: 'AGENT' };

describe('TicketDetailPage', () => {
  let httpMock: HttpTestingController;
  let update: ReturnType<typeof vi.fn>;
  let addComment: ReturnType<typeof vi.fn>;
  let currentUser: ReturnType<typeof signal<UserSummary | null>>;

  beforeEach(() => {
    update = vi.fn();
    addComment = vi.fn();
    currentUser = signal<UserSummary | null>(CUSTOMER);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: TicketsApiService, useValue: { update, addComment } },
        {
          provide: LookupService,
          useValue: {
            categories: () => Promise.resolve([]),
            teams: () => Promise.resolve([]),
            agents: () => Promise.resolve([]),
          },
        },
        { provide: AuthService, useValue: { currentUser } },
      ],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  function createWithTicket(detail: TicketDetail) {
    const fixture = TestBed.createComponent(TicketDetailPage);
    fixture.componentRef.setInput('id', String(detail.id));
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/tickets/${detail.id}`).flush(detail);
    return fixture;
  }

  it('loads and renders the ticket detail for the given id', async () => {
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Cannot log in');
  });

  it('customers cannot manage the ticket (canManage is false)', async () => {
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();

    expect(fixture.componentInstance.canManage()).toBe(false);
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Save changes');
  });

  it('agents, managers and admins can manage the ticket (canManage is true)', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();

    expect(fixture.componentInstance.canManage()).toBe(true);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Save changes');
  });

  it('populates the edit form from the loaded ticket', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(
      ticketDetail({ assignee: AGENT, team: { id: 5, name: 'Platform', description: null } }),
    );
    await fixture.whenStable();

    expect(fixture.componentInstance.editModel()).toEqual({
      title: 'Cannot log in',
      description: 'Login keeps failing',
      status: 'OPEN',
      priority: 'HIGH',
      categoryId: '1',
      assigneeId: '2',
      teamId: '5',
    });
  });

  it('saveChanges sends the mapped payload with the current version and reloads on success', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(ticketDetail({ version: 3 }));
    await fixture.whenStable();
    update.mockResolvedValue(ticketDetail({ version: 4 }));

    const component = fixture.componentInstance;
    component.editModel.set({
      title: 'Updated title',
      description: 'Updated description',
      status: 'RESOLVED',
      priority: 'LOW',
      categoryId: '1',
      assigneeId: '',
      teamId: '',
    });

    await component.saveChanges();

    expect(update).toHaveBeenCalledWith(42, {
      title: 'Updated title',
      description: 'Updated description',
      status: 'RESOLVED',
      priority: 'LOW',
      categoryId: 1,
      assigneeId: null,
      teamId: null,
      version: 3,
    });

    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/tickets/42`).flush(ticketDetail({ version: 4 }));
    await fixture.whenStable();
    expect(component.saveError()).toBeNull();
    expect(component.saving()).toBe(false);
  });

  it('saveChanges reloads and shows a conflict message on a 409 response', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(ticketDetail({ version: 0 }));
    await fixture.whenStable();
    update.mockRejectedValue(
      new HttpErrorResponse({ status: 409, statusText: 'Conflict', error: { message: 'stale' } }),
    );

    await fixture.componentInstance.saveChanges();

    expect(fixture.componentInstance.saveError()).toBe(
      'This ticket changed since you loaded it. Reloading the latest version.',
    );
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/tickets/42`).flush(ticketDetail({ version: 1 }));
    await fixture.whenStable();
  });

  it('saveChanges shows a generic error message on other failures', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();
    update.mockRejectedValue(new Error('network down'));

    await fixture.componentInstance.saveChanges();

    expect(fixture.componentInstance.saveError()).toBe('Could not save changes.');
    expect(fixture.componentInstance.saving()).toBe(false);
  });

  it('submitComment posts a public comment and clears the form on success', async () => {
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();
    addComment.mockResolvedValue({ id: 9, author: CUSTOMER, body: 'hi', internal: false, createdAt: '' });

    const component = fixture.componentInstance;
    component.commentModel.set({ body: 'hi', internal: true });

    await component.submitComment();

    // Customers can never post internal notes, even if the model has it set.
    expect(addComment).toHaveBeenCalledWith(42, { body: 'hi', internal: false });
    expect(component.commentModel()).toEqual({ body: '', internal: false });

    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/tickets/42`).flush(ticketDetail());
    await fixture.whenStable();
  });

  it('submitComment allows internal notes for managing roles', async () => {
    currentUser.set(AGENT);
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();
    addComment.mockResolvedValue({ id: 9, author: AGENT, body: 'note', internal: true, createdAt: '' });

    const component = fixture.componentInstance;
    component.commentModel.set({ body: 'note', internal: true });

    await component.submitComment();

    expect(addComment).toHaveBeenCalledWith(42, { body: 'note', internal: true });
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/tickets/42`).flush(ticketDetail());
    await fixture.whenStable();
  });

  it('submitComment shows an error message and keeps the draft on failure', async () => {
    const fixture = createWithTicket(ticketDetail());
    await fixture.whenStable();
    addComment.mockRejectedValue(new Error('boom'));

    const component = fixture.componentInstance;
    component.commentModel.set({ body: 'hi', internal: false });

    await component.submitComment();

    expect(component.commentError()).toBe('Could not post the comment.');
    expect(component.commentModel().body).toBe('hi');
    expect(component.commentSubmitting()).toBe(false);
  });
});
