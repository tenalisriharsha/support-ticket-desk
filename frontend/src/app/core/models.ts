export type Role = 'CUSTOMER' | 'AGENT' | 'MANAGER' | 'ADMIN';

export type TicketStatus = 'NEW' | 'OPEN' | 'PENDING_CUSTOMER' | 'RESOLVED' | 'CLOSED';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export interface UserSummary {
  id: number;
  email: string;
  fullName: string;
  role: Role;
}

export interface Team {
  id: number;
  name: string;
  description: string | null;
}

export interface Category {
  id: number;
  name: string;
  description: string | null;
}

export interface TicketSummary {
  id: number;
  title: string;
  status: TicketStatus;
  priority: TicketPriority;
  category: Category;
  requester: UserSummary;
  assignee: UserSummary | null;
  team: Team | null;
  createdAt: string;
  updatedAt: string;
}

export interface Comment {
  id: number;
  author: UserSummary;
  body: string;
  internal: boolean;
  createdAt: string;
}

export interface Attachment {
  id: number;
  filename: string;
  contentType: string;
  sizeBytes: number;
  uploadedBy: UserSummary;
  createdAt: string;
}

export interface ActivityEntry {
  id: number;
  actor: UserSummary | null;
  action: string;
  details: string | null;
  createdAt: string;
}

export interface TicketDetail extends TicketSummary {
  description: string;
  version: number;
  comments: Comment[];
  attachments: Attachment[];
  activity: ActivityEntry[];
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}

export interface TicketCreateRequest {
  title: string;
  description: string;
  priority: TicketPriority;
  categoryId: number | null;
}

export interface TicketUpdateRequest {
  title: string;
  description: string;
  status: TicketStatus;
  priority: TicketPriority;
  categoryId: number | null;
  assigneeId: number | null;
  teamId: number | null;
  version: number;
}

export interface CommentCreateRequest {
  body: string;
  internal: boolean;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  fieldErrors: Record<string, string>;
}
