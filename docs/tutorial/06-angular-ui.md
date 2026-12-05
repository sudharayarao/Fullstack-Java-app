# 6. The Angular UI

Angular is a TypeScript framework for apps that run **in the browser**. Our UI is one screen:
a form on the left (add or edit) and the contact list on the right (search, edit, delete).

```
src/app/
├── contact.ts            TypeScript interfaces: the JSON shapes
├── contact.service.ts    the only class that talks HTTP
├── app.ts                the component: state + actions
├── app.html              the template: what is drawn
├── app.css               the styles (see the repo)
└── app.config.ts         app-wide providers (HttpClient)
```

## Step 1: create the app

From the project root:

```bash
npx @angular/cli@22 new frontend --style=css --routing=false --ssr=false --defaults
cd frontend
```

`npx` downloads the Angular CLI just for this command. The result is a ready-to-run app.
Modern Angular defaults used here: **standalone components** (no `NgModule`), **signals** for
state, the new `@if` / `@for` template syntax, and **Vitest** for unit tests.

## Step 2: describe the data

### `src/app/contact.ts`

```ts
/** A contact as the REST API returns it (mirrors ContactResponse.java). */
export interface Contact {
  id: number;
  firstName: string;
  lastName: string;
  fullName: string;
  email: string;
  phone: string;
  createdAt: string;
  updatedAt: string;
}

/** What the UI sends (mirrors ContactRequest.java). */
export interface ContactRequest {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
}

/** The error body the API sends (see GlobalExceptionHandler.java). */
export interface ApiProblem {
  status: number;
  title: string;
  detail: string;
  errors?: Record<string, string>;
}
```

Interfaces exist only at compile time: they let the TypeScript compiler catch typos like
`contact.fristName` before you ever open the browser.

## Step 3: the API service

### `src/app/contact.service.ts`

```ts
@Injectable({ providedIn: 'root' })
export class ContactService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = '/api/contacts';

  list(search = ''): Observable<Contact[]> {
    const params = search.trim() ? new HttpParams().set('q', search.trim()) : undefined;
    return this.http.get<Contact[]>(this.baseUrl, { params });
  }
  create(contact: ContactRequest): Observable<Contact> {
    return this.http.post<Contact>(this.baseUrl, contact);
  }
  update(id: number, contact: ContactRequest): Observable<Contact> {
    return this.http.put<Contact>(`${this.baseUrl}/${id}`, contact);
  }
  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }
}
```

Note the URL is **relative**: `/api/contacts`, not `http://localhost:8080/api/contacts`. The
browser sends it to whatever server served the page. That server forwards it to Spring Boot
(during development: `ng serve`, step 6; in Docker: the Node server, Chapter 7). So the UI
never hard-codes where the API lives, and the browser never makes a cross-origin call (no CORS).

`HttpClient` must be switched on once for the whole app:

### `src/app/app.config.ts`

```ts
export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideHttpClient(),
  ],
};
```

## Step 4: the component (state and actions)

### `src/app/app.ts` (key parts; full file in the repo)

```ts
@Component({
  selector: 'app-root',
  imports: [ReactiveFormsModule],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App implements OnInit {
  private readonly api = inject(ContactService);
  private readonly fb = inject(FormBuilder);

  // State lives in signals. When one changes, Angular redraws what reads it.
  readonly contacts = signal<Contact[]>([]);
  readonly editingId = signal<number | null>(null);     // null = adding, number = editing
  readonly confirmDeleteId = signal<number | null>(null);
  readonly search = signal('');
  readonly message = signal<{ kind: 'ok' | 'error'; text: string } | null>(null);
  readonly serverErrors = signal<Record<string, string>>({});

  // A reactive form: the same rules as ContactRequest.java, for instant feedback.
  readonly form = this.fb.nonNullable.group({
    firstName: ['', [Validators.required, Validators.maxLength(50)]],
    lastName:  ['', [Validators.required, Validators.maxLength(50)]],
    email:     ['', [Validators.required, Validators.email, Validators.maxLength(120)]],
    phone:     ['', [Validators.required, Validators.pattern(/^\+?[0-9 ().-]{7,25}$/)]],
  });

  ngOnInit(): void { this.load(); }

  load(): void {
    this.api.list(this.search()).subscribe({
      next: (list) => this.contacts.set(list),
      error: (err: HttpErrorResponse) => this.showError(err),
    });
  }

  save(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }   // show the errors
    const request = this.form.getRawValue();
    const id = this.editingId();
    const call = id === null ? this.api.create(request) : this.api.update(id, request);
    call.subscribe({
      next: (saved) => {
        this.message.set({ kind: 'ok', text: `Saved ${saved.fullName}.` });
        this.resetForm();
        this.load();
      },
      error: (err: HttpErrorResponse) => this.showError(err),
    });
  }

  edit(contact: Contact): void {
    this.editingId.set(contact.id);
    this.form.setValue({ firstName: contact.firstName, lastName: contact.lastName,
                         email: contact.email, phone: contact.phone });
  }

  remove(contact: Contact): void {
    this.api.delete(contact.id).subscribe(() => this.load());
  }

  private showError(err: HttpErrorResponse): void {
    const problem = err.error as ApiProblem | null;
    if (problem?.errors) this.serverErrors.set(problem.errors);   // e.g. { email: "...exists" }
    this.message.set({ kind: 'error', text: problem?.detail ?? err.message });
  }
}
```

Validation happens **twice**, on purpose: the browser checks for instant feedback, the server
checks because the browser can be bypassed. Some rules (duplicate email) only the server
can check; its `errors` map is shown under the matching field.

## Step 5: the template

### `src/app/app.html` (the important parts)

```html
<form [formGroup]="form" (ngSubmit)="save()" novalidate>
  <label>
    Email
    <input formControlName="email" type="email" />
    @if (fieldError('email'); as e) { <span class="field-error">{{ e }}</span> }
  </label>
  <!-- firstName, lastName, phone: the same pattern -->
  <button type="submit">{{ editingId() === null ? 'Add contact' : 'Save changes' }}</button>
</form>

<input type="search" placeholder="Search name or email"
       [value]="search()" (input)="onSearch($any($event.target).value)" />

<ul>
  @for (c of contacts(); track c.id) {
    <li>
      <strong>{{ c.fullName }}</strong> {{ c.email }} {{ formatPhone(c.phone) }}
      @if (confirmDeleteId() === c.id) {
        Delete?
        <button (click)="remove(c)">Yes</button>
        <button (click)="confirmDeleteId.set(null)">No</button>
      } @else {
        <button (click)="edit(c)">Edit</button>
        <button (click)="confirmDeleteId.set(c.id)">Delete</button>
      }
    </li>
  } @empty {
    <li>No contacts yet. Add one!</li>
  }
</ul>
```

| Syntax | Meaning |
|---|---|
| `{{ value }}` | print a value |
| `[value]="x"` | **property binding**: set a DOM property from code |
| `(click)="f()"` | **event binding**: call code when something happens |
| `formControlName` | connect an input to a form control |
| `@if` / `@for` / `@empty` | control flow; `track c.id` tells Angular which row is which |
| `contacts()` | read a signal (signals are functions) |

The delete confirmation is part of the row, not a browser `confirm()` pop-up: it cannot be
dismissed by accident and works the same on every device. Copy `app.css` and
`src/styles.css` from the repo for the look (cards, light and dark mode).

## Step 6: run it against the API

`ng serve` must forward `/api` to Spring Boot on port 8080. Create:

### `frontend/proxy.conf.json`

```json
{
  "/api": { "target": "http://localhost:8080", "secure": false, "changeOrigin": true }
}
```

and point `ng serve` at it in `angular.json`, under `projects.frontend.architect.serve`:

```json
"options": { "proxyConfig": "proxy.conf.json" }
```

With MySQL (Chapter 2) and the API (Chapter 3) running:

```bash
npm start            # = ng serve
```

Open **http://localhost:4200**. Add a contact with messy input such as `katherine` /
`johnson` / `Katherine@NASA.gov` / `757.555.0100` and watch it come back cleaned up. Edit it
and type Ada's email: the 409 message appears under the Email field.

## Step 7: UI unit tests

`src/app/contact.service.spec.ts` checks each method calls the right URL and verb, using
`HttpTestingController` (a fake backend). `src/app/app.spec.ts` checks the list renders and
that an empty form never calls the API.

```bash
npx ng test --watch=false
```

```
Test Files  2 passed (2)
     Tests  4 passed (4)
```

Next: [7. The Node.js server](07-node-server.md)
