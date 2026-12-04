import { Component, inject, resource, signal } from '@angular/core';
import { FieldTree, FormField, maxLength, required, schema, form } from '@angular/forms/signals';
import { Router } from '@angular/router';
import { LookupService } from '../../../core/lookup.service';
import { TicketPriority } from '../../../core/models';
import { TicketsApiService } from '../../../core/tickets-api.service';

interface TicketCreateModel {
  title: string;
  description: string;
  priority: TicketPriority;
  categoryId: string;
}

const ticketCreateSchema = schema<TicketCreateModel>((path) => {
  required(path.title, { message: 'Title is required' });
  maxLength(path.title, 200);
  required(path.description, { message: 'Description is required' });
  maxLength(path.description, 4000);
  required(path.categoryId, { message: 'Category is required' });
});

@Component({
  selector: 'app-ticket-create',
  imports: [FormField],
  templateUrl: './ticket-create.html',
})
export class TicketCreate {
  private readonly ticketsApi = inject(TicketsApiService);
  private readonly lookupService = inject(LookupService);
  private readonly router = inject(Router);

  readonly priorities: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

  readonly categoriesResource = resource({
    loader: () => this.lookupService.categories(),
  });

  readonly model = signal<TicketCreateModel>({
    title: '',
    description: '',
    priority: 'MEDIUM',
    categoryId: '',
  });
  readonly ticketForm: FieldTree<TicketCreateModel> = form(this.model, ticketCreateSchema);

  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);

  async submit(): Promise<void> {
    if (!this.ticketForm().valid()) {
      return;
    }
    this.submitting.set(true);
    this.errorMessage.set(null);
    try {
      const value = this.model();
      const created = await this.ticketsApi.create({
        title: value.title,
        description: value.description,
        priority: value.priority,
        categoryId: value.categoryId ? Number(value.categoryId) : null,
      });
      await this.router.navigate(['/tickets', created.id]);
    } catch {
      this.errorMessage.set('Could not create the ticket. Please check the form and try again.');
    } finally {
      this.submitting.set(false);
    }
  }
}
