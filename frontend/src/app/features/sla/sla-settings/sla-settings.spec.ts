import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { API_BASE_URL } from '../../../core/api-config';
import { EscalationRule, SlaPolicy } from '../../../core/models';
import { SlaSettings } from './sla-settings';

function policy(overrides: Partial<SlaPolicy> = {}): SlaPolicy {
  return {
    id: 1,
    priority: 'LOW',
    firstResponseMinutes: 240,
    resolutionMinutes: 2880,
    warningThresholdPercent: 80,
    version: 2,
    ...overrides,
  };
}

function rule(overrides: Partial<EscalationRule> = {}): EscalationRule {
  return {
    id: 1,
    priority: 'LOW',
    enabled: true,
    raisePriorityOnBreach: false,
    reassignToTeamLeadOnBreach: false,
    notifyTeamLeadOnBreach: false,
    version: 2,
    ...overrides,
  };
}

describe('SlaSettings', () => {
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  function createAndLoad(policies: SlaPolicy[], rules: EscalationRule[]) {
    const fixture = TestBed.createComponent(SlaSettings);
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/sla-policies`).flush(policies);
    httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules`).flush(rules);
    return fixture;
  }

  it('loads policies and escalation rules into the form model', async () => {
    const fixture = createAndLoad(
      [policy({ firstResponseMinutes: 15 })],
      [rule({ raisePriorityOnBreach: true })],
    );
    await fixture.whenStable();

    expect(fixture.componentInstance.policyModel().LOW.firstResponseMinutes).toBe(15);
    expect(fixture.componentInstance.ruleModel().LOW.raisePriorityOnBreach).toBe(true);
  });

  it('savePolicy sends a PUT with the edited row and the version tracked from the last load', async () => {
    const fixture = createAndLoad([policy({ priority: 'URGENT', version: 5 })], []);
    await fixture.whenStable();

    const savePromise = fixture.componentInstance.savePolicy('URGENT');

    const req = httpMock.expectOne(`${API_BASE_URL}/api/sla-policies/URGENT`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.version).toBe(5);
    req.flush(policy({ priority: 'URGENT', version: 6 }));
    await savePromise;

    expect(fixture.componentInstance.savingPolicy()).toBeNull();
    expect(fixture.componentInstance.policyError()).toBeNull();
  });

  it('savePolicy failure surfaces an error and reloads the policies resource', async () => {
    const fixture = createAndLoad([policy({ priority: 'URGENT', version: 5 })], []);
    await fixture.whenStable();

    const savePromise = fixture.componentInstance.savePolicy('URGENT');
    httpMock
      .expectOne(`${API_BASE_URL}/api/sla-policies/URGENT`)
      .flush('conflict', { status: 409, statusText: 'Conflict' });
    await savePromise;
    fixture.detectChanges();

    expect(fixture.componentInstance.policyError()).not.toBeNull();
    httpMock
      .expectOne(`${API_BASE_URL}/api/sla-policies`)
      .flush([policy({ priority: 'URGENT', version: 5 })]);
  });

  it('savePolicy validation failure (400) shows the field error and keeps the typed value instead of reloading', async () => {
    const fixture = createAndLoad([policy({ priority: 'URGENT', version: 5 })], []);
    await fixture.whenStable();

    fixture.componentInstance.policyModel.update((model) => ({
      ...model,
      URGENT: { ...model.URGENT, warningThresholdPercent: 500 },
    }));

    const savePromise = fixture.componentInstance.savePolicy('URGENT');
    httpMock.expectOne(`${API_BASE_URL}/api/sla-policies/URGENT`).flush(
      {
        timestamp: new Date().toISOString(),
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed',
        fieldErrors: { warningThresholdPercent: 'must be less than or equal to 100' },
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await savePromise;
    fixture.detectChanges();

    expect(fixture.componentInstance.policyError()).toContain('must be less than or equal to 100');
    expect(fixture.componentInstance.policyError()).not.toContain('Someone else');
    expect(fixture.componentInstance.policyModel().URGENT.warningThresholdPercent).toBe(500);
    // A validation failure must not trigger the "concurrent edit" reload — httpMock.verify()
    // in afterEach fails this test if an unexpected GET to /api/sla-policies is outstanding.
  });

  it('saveRule sends a PUT with the edited row and the version tracked from the last load', async () => {
    const fixture = createAndLoad([], [rule({ priority: 'HIGH', version: 3 })]);
    await fixture.whenStable();

    fixture.componentInstance.ruleModel.update((model) => ({
      ...model,
      HIGH: { ...model.HIGH, notifyTeamLeadOnBreach: true },
    }));

    const savePromise = fixture.componentInstance.saveRule('HIGH');

    const req = httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules/HIGH`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.version).toBe(3);
    expect(req.request.body.notifyTeamLeadOnBreach).toBe(true);
    req.flush(rule({ priority: 'HIGH', version: 4, notifyTeamLeadOnBreach: true }));
    await savePromise;

    expect(fixture.componentInstance.savingRule()).toBeNull();
    expect(fixture.componentInstance.ruleError()).toBeNull();
  });

  it('saveRule failure surfaces an error and reloads the escalation-rules resource', async () => {
    const fixture = createAndLoad([], [rule({ priority: 'HIGH', version: 3 })]);
    await fixture.whenStable();

    const savePromise = fixture.componentInstance.saveRule('HIGH');
    httpMock
      .expectOne(`${API_BASE_URL}/api/escalation-rules/HIGH`)
      .flush('conflict', { status: 409, statusText: 'Conflict' });
    await savePromise;
    fixture.detectChanges();

    expect(fixture.componentInstance.ruleError()).not.toBeNull();
    httpMock
      .expectOne(`${API_BASE_URL}/api/escalation-rules`)
      .flush([rule({ priority: 'HIGH', version: 3 })]);
  });

  it('saveRule validation failure (400) shows the field error and keeps the typed value instead of reloading', async () => {
    const fixture = createAndLoad([], [rule({ priority: 'HIGH', version: 3 })]);
    await fixture.whenStable();

    fixture.componentInstance.ruleModel.update((model) => ({
      ...model,
      HIGH: { ...model.HIGH, notifyTeamLeadOnBreach: true },
    }));

    const savePromise = fixture.componentInstance.saveRule('HIGH');
    httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules/HIGH`).flush(
      {
        timestamp: new Date().toISOString(),
        status: 400,
        error: 'Bad Request',
        message: 'Validation failed',
        fieldErrors: { version: 'must not be null' },
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await savePromise;
    fixture.detectChanges();

    expect(fixture.componentInstance.ruleError()).toContain('must not be null');
    expect(fixture.componentInstance.ruleError()).not.toContain('Someone else');
    expect(fixture.componentInstance.ruleModel().HIGH.notifyTeamLeadOnBreach).toBe(true);
    // A validation failure must not trigger the "concurrent edit" reload — httpMock.verify()
    // in afterEach fails this test if an unexpected GET to /api/escalation-rules is outstanding.
  });

  it('labels every policy input with its priority for assistive technology', () => {
    const fixture = TestBed.createComponent(SlaSettings);
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/sla-policies`).flush([]);
    httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules`).flush([]);

    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('input[aria-label="LOW first response minutes"]')).not.toBeNull();
    expect(root.querySelector('input[aria-label="URGENT resolution minutes"]')).not.toBeNull();
    expect(root.querySelector('input[aria-label="HIGH warning threshold percent"]')).not.toBeNull();
  });

  it('labels every escalation rule checkbox with its priority for assistive technology', () => {
    const fixture = TestBed.createComponent(SlaSettings);
    fixture.detectChanges();
    httpMock.expectOne(`${API_BASE_URL}/api/sla-policies`).flush([]);
    httpMock.expectOne(`${API_BASE_URL}/api/escalation-rules`).flush([]);

    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('input[aria-label="MEDIUM escalation enabled"]')).not.toBeNull();
    expect(root.querySelector('input[aria-label="LOW raise priority on breach"]')).not.toBeNull();
    expect(
      root.querySelector('input[aria-label="HIGH reassign to team lead on breach"]'),
    ).not.toBeNull();
    expect(
      root.querySelector('input[aria-label="URGENT notify team lead on breach"]'),
    ).not.toBeNull();
  });
});
