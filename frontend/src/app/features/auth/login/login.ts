import { Component, inject, signal } from '@angular/core';
import { FieldTree, FormField, required, schema, form } from '@angular/forms/signals';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/auth.service';

interface LoginModel {
  email: string;
  password: string;
}

const loginSchema = schema<LoginModel>((path) => {
  required(path.email, { message: 'Email is required' });
  required(path.password, { message: 'Password is required' });
});

@Component({
  selector: 'app-login',
  imports: [FormField],
  templateUrl: './login.html',
})
export class Login {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly model = signal<LoginModel>({ email: '', password: '' });
  readonly loginForm: FieldTree<LoginModel> = form(this.model, loginSchema);

  readonly submitting = signal(false);
  readonly errorMessage = signal<string | null>(null);

  async submit(): Promise<void> {
    if (!this.loginForm().valid()) {
      return;
    }
    this.submitting.set(true);
    this.errorMessage.set(null);
    try {
      const { email, password } = this.model();
      await this.auth.login(email, password);
      const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') ?? '/tickets';
      await this.router.navigateByUrl(returnUrl);
    } catch {
      this.errorMessage.set('Invalid email or password.');
    } finally {
      this.submitting.set(false);
    }
  }
}
