import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LookupService } from '../../../core/lookup.service';
import { TicketsApiService } from '../../../core/tickets-api.service';
import { TicketCreate } from './ticket-create';

describe('TicketCreate', () => {
  let create: ReturnType<typeof vi.fn>;
  let navigate: ReturnType<typeof vi.fn>;
  let categories: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    create = vi.fn();
    navigate = vi.fn().mockResolvedValue(true);
    categories = vi.fn().mockResolvedValue([{ id: 3, name: 'Bug', description: null }]);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: TicketsApiService, useValue: { create } },
        { provide: LookupService, useValue: { categories } },
        { provide: Router, useValue: { navigate } },
      ],
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('does not submit while required fields are missing', async () => {
    const fixture = TestBed.createComponent(TicketCreate);
    fixture.detectChanges();

    await fixture.componentInstance.submit();

    expect(create).not.toHaveBeenCalled();
  });

  it('submits the mapped payload and navigates to the created ticket', async () => {
    create.mockResolvedValue({ id: 99 });
    const fixture = TestBed.createComponent(TicketCreate);
    const component = fixture.componentInstance;
    component.model.set({ title: 'Broken chart', description: 'It never loads', priority: 'HIGH', categoryId: '3' });
    fixture.detectChanges();

    await component.submit();

    expect(create).toHaveBeenCalledWith({
      title: 'Broken chart',
      description: 'It never loads',
      priority: 'HIGH',
      categoryId: 3,
    });
    expect(navigate).toHaveBeenCalledWith(['/tickets', 99]);
    expect(component.errorMessage()).toBeNull();
  });

  it('shows an error message and does not navigate when creation fails', async () => {
    create.mockRejectedValue(new Error('boom'));
    const fixture = TestBed.createComponent(TicketCreate);
    const component = fixture.componentInstance;
    component.model.set({ title: 'Broken chart', description: 'It never loads', priority: 'HIGH', categoryId: '3' });
    fixture.detectChanges();

    await component.submit();

    expect(component.errorMessage()).toBe('Could not create the ticket. Please check the form and try again.');
    expect(navigate).not.toHaveBeenCalled();
    expect(component.submitting()).toBe(false);
  });
});
