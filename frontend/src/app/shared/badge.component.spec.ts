import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { PriorityBadgeComponent, StatusBadgeComponent } from './badge.component';

@Component({
  template: `<app-status-badge [value]="status" />`,
  imports: [StatusBadgeComponent],
})
class StatusHost {
  status = 'PENDING_CUSTOMER';
}

@Component({
  template: `<app-priority-badge [value]="priority" />`,
  imports: [PriorityBadgeComponent],
})
class PriorityHost {
  priority = 'URGENT';
}

describe('StatusBadgeComponent', () => {
  it('renders the status with underscores replaced by spaces', () => {
    const fixture = TestBed.createComponent(StatusHost);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent?.trim();
    expect(text).toBe('PENDING CUSTOMER');
  });

  it('applies a lowercase status-specific CSS class', () => {
    const fixture = TestBed.createComponent(StatusHost);
    fixture.detectChanges();

    const span = (fixture.nativeElement as HTMLElement).querySelector('span');
    expect(span?.className).toContain('badge--status-pending_customer');
  });
});

describe('PriorityBadgeComponent', () => {
  it('renders the raw priority value', () => {
    const fixture = TestBed.createComponent(PriorityHost);
    fixture.detectChanges();

    const text = (fixture.nativeElement as HTMLElement).textContent?.trim();
    expect(text).toBe('URGENT');
  });

  it('applies a lowercase priority-specific CSS class', () => {
    const fixture = TestBed.createComponent(PriorityHost);
    fixture.detectChanges();

    const span = (fixture.nativeElement as HTMLElement).querySelector('span');
    expect(span?.className).toContain('badge--priority-urgent');
  });
});
