import { HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, resource, signal, untracked } from '@angular/core';
import { FieldTree, FormField, max, min, schema, form } from '@angular/forms/signals';
import { SlaApiService } from '../../../core/sla-api.service';
import { ApiError, TicketPriority } from '../../../core/models';

interface PolicyRow {
  firstResponseMinutes: number;
  resolutionMinutes: number;
  warningThresholdPercent: number;
}

interface PolicyFormModel {
  LOW: PolicyRow;
  MEDIUM: PolicyRow;
  HIGH: PolicyRow;
  URGENT: PolicyRow;
}

interface RuleRow {
  enabled: boolean;
  raisePriorityOnBreach: boolean;
  reassignToTeamLeadOnBreach: boolean;
  notifyTeamLeadOnBreach: boolean;
}

interface RuleFormModel {
  LOW: RuleRow;
  MEDIUM: RuleRow;
  HIGH: RuleRow;
  URGENT: RuleRow;
}

function fieldErrorsMessage(fieldErrors: Record<string, string>): string {
  return Object.entries(fieldErrors)
    .map(([field, message]) => `${field}: ${message}`)
    .join('; ');
}

const EMPTY_POLICY_ROW: PolicyRow = { firstResponseMinutes: 1, resolutionMinutes: 1, warningThresholdPercent: 80 };
const EMPTY_RULE_ROW: RuleRow = {
  enabled: true,
  raisePriorityOnBreach: false,
  reassignToTeamLeadOnBreach: false,
  notifyTeamLeadOnBreach: false,
};

const policySchema = schema<PolicyFormModel>((path) => {
  for (const priority of ['LOW', 'MEDIUM', 'HIGH', 'URGENT'] as const) {
    min(path[priority].firstResponseMinutes, 1);
    min(path[priority].resolutionMinutes, 1);
    min(path[priority].warningThresholdPercent, 1);
    max(path[priority].warningThresholdPercent, 100);
  }
});

@Component({
  selector: 'app-sla-settings',
  imports: [FormField],
  templateUrl: './sla-settings.html',
})
export class SlaSettings {
  private readonly slaApi = inject(SlaApiService);

  readonly priorities: TicketPriority[] = ['LOW', 'MEDIUM', 'HIGH', 'URGENT'];

  readonly policiesResource = resource({ loader: () => this.slaApi.policies() });
  readonly rulesResource = resource({ loader: () => this.slaApi.escalationRules() });

  private readonly policyVersions = signal<Record<TicketPriority, number>>({
    LOW: 0,
    MEDIUM: 0,
    HIGH: 0,
    URGENT: 0,
  });
  private readonly ruleVersions = signal<Record<TicketPriority, number>>({ LOW: 0, MEDIUM: 0, HIGH: 0, URGENT: 0 });

  readonly policyModel = signal<PolicyFormModel>({
    LOW: { ...EMPTY_POLICY_ROW },
    MEDIUM: { ...EMPTY_POLICY_ROW },
    HIGH: { ...EMPTY_POLICY_ROW },
    URGENT: { ...EMPTY_POLICY_ROW },
  });
  readonly policyForm: FieldTree<PolicyFormModel> = form(this.policyModel, policySchema);

  readonly ruleModel = signal<RuleFormModel>({
    LOW: { ...EMPTY_RULE_ROW },
    MEDIUM: { ...EMPTY_RULE_ROW },
    HIGH: { ...EMPTY_RULE_ROW },
    URGENT: { ...EMPTY_RULE_ROW },
  });
  readonly ruleForm: FieldTree<RuleFormModel> = form(this.ruleModel, schema<RuleFormModel>(() => {}));

  readonly savingPolicy = signal<TicketPriority | null>(null);
  readonly savingRule = signal<TicketPriority | null>(null);
  readonly policyError = signal<string | null>(null);
  readonly ruleError = signal<string | null>(null);

  constructor() {
    effect(() => {
      if (!this.policiesResource.hasValue()) {
        return;
      }
      const policies = this.policiesResource.value();
      untracked(() => {
        const model = { ...this.policyModel() };
        const versions = { ...this.policyVersions() };
        for (const policy of policies) {
          model[policy.priority] = {
            firstResponseMinutes: policy.firstResponseMinutes,
            resolutionMinutes: policy.resolutionMinutes,
            warningThresholdPercent: policy.warningThresholdPercent,
          };
          versions[policy.priority] = policy.version;
        }
        this.policyModel.set(model);
        this.policyVersions.set(versions);
      });
    });

    effect(() => {
      if (!this.rulesResource.hasValue()) {
        return;
      }
      const rules = this.rulesResource.value();
      untracked(() => {
        const model = { ...this.ruleModel() };
        const versions = { ...this.ruleVersions() };
        for (const rule of rules) {
          model[rule.priority] = {
            enabled: rule.enabled,
            raisePriorityOnBreach: rule.raisePriorityOnBreach,
            reassignToTeamLeadOnBreach: rule.reassignToTeamLeadOnBreach,
            notifyTeamLeadOnBreach: rule.notifyTeamLeadOnBreach,
          };
          versions[rule.priority] = rule.version;
        }
        this.ruleModel.set(model);
        this.ruleVersions.set(versions);
      });
    });
  }

  async savePolicy(priority: TicketPriority): Promise<void> {
    this.savingPolicy.set(priority);
    this.policyError.set(null);
    try {
      const row = this.policyModel()[priority];
      const updated = await this.slaApi.updatePolicy(priority, { ...row, version: this.policyVersions()[priority] });
      this.policyVersions.update((versions) => ({ ...versions, [priority]: updated.version }));
    } catch (err) {
      if (err instanceof HttpErrorResponse && err.status === 400) {
        this.policyError.set(fieldErrorsMessage((err.error as ApiError).fieldErrors));
      } else {
        this.policyError.set('Could not save this policy. Someone else may have just edited it — reloading.');
        this.policiesResource.reload();
      }
    } finally {
      this.savingPolicy.set(null);
    }
  }

  async saveRule(priority: TicketPriority): Promise<void> {
    this.savingRule.set(priority);
    this.ruleError.set(null);
    try {
      const row = this.ruleModel()[priority];
      const updated = await this.slaApi.updateEscalationRule(priority, { ...row, version: this.ruleVersions()[priority] });
      this.ruleVersions.update((versions) => ({ ...versions, [priority]: updated.version }));
    } catch (err) {
      if (err instanceof HttpErrorResponse && err.status === 400) {
        this.ruleError.set(fieldErrorsMessage((err.error as ApiError).fieldErrors));
      } else {
        this.ruleError.set('Could not save this rule. Someone else may have just edited it — reloading.');
        this.rulesResource.reload();
      }
    } finally {
      this.savingRule.set(null);
    }
  }
}
