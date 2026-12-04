import { Routes } from '@angular/router';
import { TicketCreate } from './ticket-create/ticket-create';
import { TicketDetailPage } from './ticket-detail/ticket-detail';
import { TicketList } from './ticket-list/ticket-list';

export const TICKETS_ROUTES: Routes = [
  { path: '', component: TicketList },
  { path: 'new', component: TicketCreate },
  { path: ':id', component: TicketDetailPage },
];
