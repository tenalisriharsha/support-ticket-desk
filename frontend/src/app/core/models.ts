export type Role = 'CUSTOMER' | 'AGENT' | 'MANAGER' | 'ADMIN';

export type TicketStatus = 'NEW' | 'OPEN' | 'PENDING_CUSTOMER' | 'RESOLVED' | 'CLOSED';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export type SlaStatus = 'ON_TRACK' | 'WARNING' | 'PAUSED' | 'BREACHED' | 'MET';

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

export interface SlaSummary {
  firstResponseDueAt: string;
  firstRespondedAt: string | null;
  firstResponseStatus: SlaStatus;
  resolutionDueAt: string;
  resolvedAt: string | null;
  resolutionStatus: SlaStatus;
  paused: boolean;
  escalated: boolean;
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
  sla?: SlaSummary | null;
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

export interface SlaPolicy {
  id: number;
  priority: TicketPriority;
  firstResponseMinutes: number;
  resolutionMinutes: number;
  warningThresholdPercent: number;
  version: number;
}

export interface SlaPolicyUpdateRequest {
  firstResponseMinutes: number;
  resolutionMinutes: number;
  warningThresholdPercent: number;
  version: number;
}

export interface EscalationRule {
  id: number;
  priority: TicketPriority;
  enabled: boolean;
  raisePriorityOnBreach: boolean;
  reassignToTeamLeadOnBreach: boolean;
  notifyTeamLeadOnBreach: boolean;
  version: number;
}

export interface EscalationRuleUpdateRequest {
  enabled: boolean;
  raisePriorityOnBreach: boolean;
  reassignToTeamLeadOnBreach: boolean;
  notifyTeamLeadOnBreach: boolean;
  version: number;
}

export interface StatusCount {
  status: TicketStatus;
  count: number;
}

export interface PriorityCount {
  priority: TicketPriority;
  count: number;
}

export interface DashboardSnapshot {
  openTicketCount: number;
  ticketsByStatus: StatusCount[];
  openTicketsByPriority: PriorityCount[];
  slaTrackedCount: number;
  slaBreachedCount: number;
  slaComplianceRate: number;
  avgFirstResponseMinutes: number | null;
  avgResolutionMinutes: number | null;
}

export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  fieldErrors: Record<string, string>;
}
