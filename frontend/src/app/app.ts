import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiProblem, Contact, ContactRequest } from './contact';
import { ContactService } from './contact.service';

/**
 * The whole app is one screen: a form on the left (add or edit) and the
 * contact list on the right (search, edit, delete).
 *
 * State lives in signals: when a signal changes, Angular re-renders only
 * the parts of the template that read it.
 */
@Component({
  selector: 'app-root',
  imports: [ReactiveFormsModule],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit {
  private readonly api = inject(ContactService);
  private readonly fb = inject(FormBuilder);

  readonly contacts = signal<Contact[]>([]);
  readonly loading = signal(false);
  readonly saving = signal(false);
  readonly editingId = signal<number | null>(null);
  readonly confirmDeleteId = signal<number | null>(null);
  readonly search = signal('');
  readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  /** Field errors sent back by the server (for example a duplicate email). */
  readonly serverErrors = signal<Record<string, string>>({});

  /** Client-side checks give instant feedback; the server checks again. */
  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(50)]],
    lastName: ['', [Validators.required, Validators.maxLength(50)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(120)]],
    phone: ['', [Validators.required, Validators.pattern(/^\+?[0-9 ().-]{7,25}$/)]],
  });

  constructor() {
    // Once the user edits the form, an old server error no longer applies.
    this.form.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.serverErrors.set({}));
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.list(this.search()).subscribe({
      next: (list) => {
        this.contacts.set(list);
        this.loading.set(false);
      },
      error: (err: HttpErrorResponse) => {
        this.loading.set(false);
        this.showError(err);
      },
    });
  }

  onSearch(value: string): void {
    this.search.set(value);
    this.load();
  }

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const request: ContactRequest = this.form.getRawValue();
    const id = this.editingId();
    const call = id === null ? this.api.create(request) : this.api.update(id, request);

    this.saving.set(true);
    this.serverErrors.set({});
    call.subscribe({
      next: (saved) => {
        this.saving.set(false);
        this.message.set({
          kind: 'ok',
          text: id === null ? `Added ${saved.fullName}.` : `Saved changes to ${saved.fullName}.`,
        });
        this.resetForm();
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        this.saving.set(false);
        this.showError(err);
      },
    });
  }

  edit(contact: Contact): void {
    this.editingId.set(contact.id);
    this.confirmDeleteId.set(null);
    this.serverErrors.set({});
    this.message.set(null);
    this.form.setValue({
      firstName: contact.firstName,
      lastName: contact.lastName,
      email: contact.email,
      phone: contact.phone,
    });
  }

  remove(contact: Contact): void {
    this.api.delete(contact.id).subscribe({
      next: () => {
        this.confirmDeleteId.set(null);
        if (this.editingId() === contact.id) {
          this.resetForm();
        }
        this.message.set({ kind: 'ok', text: `Deleted ${contact.fullName}.` });
        this.load();
      },
      error: (err: HttpErrorResponse) => this.showError(err),
    });
  }

  resetForm(): void {
    this.editingId.set(null);
    this.serverErrors.set({});
    this.form.reset();
  }

  /** The message to show under a field, from the server first, then the browser. */
  fieldError(name: keyof ContactRequest): string | null {
    const server = this.serverErrors()[name];
    if (server) {
      return server;
    }
    const control = this.form.controls[name];
    if (!control.touched || control.valid) {
      return null;
    }
    if (control.hasError('required')) return 'Required';
    if (control.hasError('email')) return 'Enter a valid email, like name@example.com';
    if (control.hasError('maxlength')) return 'Too long';
    if (control.hasError('pattern')) return 'Digits, spaces, ( ) . - and a leading + only';
    return 'Invalid value';
  }

  /** "+14155550101" is shown as "+1 (415) 555-0101"; other numbers as stored. */
  formatPhone(phone: string): string {
    const m = /^\+1(\d{3})(\d{3})(\d{4})$/.exec(phone);
    return m ? `+1 (${m[1]}) ${m[2]}-${m[3]}` : phone;
  }

  private showError(err: HttpErrorResponse): void {
    const problem = err.error as ApiProblem | null;
    if (problem?.errors) {
      this.serverErrors.set(problem.errors);
    }
    const text =
      err.status === 0 || err.status >= 502
        ? 'Cannot reach the API. Is the Spring Boot server running?'
        : (problem?.detail ?? err.message);
    this.message.set({ kind: 'error', text });
  }
}
