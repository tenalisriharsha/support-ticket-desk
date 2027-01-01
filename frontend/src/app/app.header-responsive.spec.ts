import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { Component, ViewEncapsulation, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, expect, it, vi } from 'vitest';
import { App } from './app';
import { AuthService } from './core/auth.service';
import { UserSummary } from './core/models';

const MANAGER: UserSummary = {
  id: 2,
  email: 'manager@test.local',
  fullName: 'Morgan Lee',
  role: 'MANAGER',
};

const PHONE_WIDTH = 375;

// Loads the real global stylesheet into the test document's styleSheets, unscoped,
// so the header rules can be inspected exactly as a browser would see them.
@Component({
  selector: 'app-global-styles-probe',
  template: '',
  styleUrl: '../styles.scss',
  encapsulation: ViewEncapsulation.None,
})
class GlobalStylesProbe {}

function mediaQueryAppliesAt(mediaText: string, width: number): boolean {
  const maxWidths = [...mediaText.matchAll(/max-width:\s*([\d.]+)px/gi)].map((m) => Number(m[1]));
  const minWidths = [...mediaText.matchAll(/min-width:\s*([\d.]+)px/gi)].map((m) => Number(m[1]));
  return maxWidths.every((max) => width <= max) && minWidths.every((min) => width >= min);
}

function effectiveDeclarationsAt(selector: string, width: number): Record<string, string> {
  const declarations: Record<string, string> = {};

  const absorb = (rule: CSSRule) => {
    const styleRule = rule as CSSRule & { selectorText?: string; style?: CSSStyleDeclaration };
    if (!styleRule.selectorText || !styleRule.style) return;
    const selectors = styleRule.selectorText.split(',').map((part) => part.trim());
    if (!selectors.includes(selector)) return;
    for (const prop of Array.from(styleRule.style)) {
      declarations[prop] = styleRule.style.getPropertyValue(prop);
    }
  };

  for (const sheet of Array.from(document.styleSheets)) {
    for (const rule of Array.from(sheet.cssRules ?? [])) {
      const conditionRule = rule as CSSRule & { media?: MediaList; cssRules?: CSSRuleList };
      if (conditionRule.media) {
        if (mediaQueryAppliesAt(conditionRule.media.mediaText, width) && conditionRule.cssRules) {
          for (const inner of Array.from(conditionRule.cssRules)) {
            absorb(inner);
          }
        }
      } else {
        absorb(rule);
      }
    }
  }

  return declarations;
}

describe('App header layout at phone width', () => {
  it('lets the header wrap so nav links and Sign out stay reachable at 375px, signed in as a manager', () => {
    const currentUser = signal<UserSummary | null>(MANAGER);

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        {
          provide: AuthService,
          useValue: { logout: vi.fn(), currentUser, isAuthenticated: () => currentUser() !== null },
        },
      ],
    });

    TestBed.createComponent(GlobalStylesProbe).detectChanges();

    const appFixture = TestBed.createComponent(App);
    appFixture.detectChanges();

    const root = appFixture.nativeElement as HTMLElement;
    expect(root.querySelector('.app-header')).not.toBeNull();
    expect(root.querySelector('.app-nav')).not.toBeNull();
    expect(root.querySelector('.session-info')).not.toBeNull();
    expect(root.textContent ?? '').toContain('Sign out');

    const header = effectiveDeclarationsAt('.app-header', PHONE_WIDTH);
    const nav = effectiveDeclarationsAt('.app-nav', PHONE_WIDTH);

    const headerWraps = header['flex-wrap'] === 'wrap' || header['flex-wrap'] === 'wrap-reverse';
    const headerStacks = (header['flex-direction'] ?? '').startsWith('column');
    const navWraps = nav['flex-wrap'] === 'wrap' || nav['flex-wrap'] === 'wrap-reverse';

    const staysOnScreenAtPhoneWidth = headerWraps || headerStacks || navWraps;

    expect(staysOnScreenAtPhoneWidth).toBe(true);
  });
});
