import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('App', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  it('loads contacts on start and shows them in the list', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();

    http.expectOne('/api/contacts').flush([
      { id: 1, firstName: 'Ada', lastName: 'Lovelace', fullName: 'Ada Lovelace',
        email: 'ada@example.com', phone: '+14155550101', createdAt: '', updatedAt: '' },
    ]);
    await fixture.whenStable();

    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.who strong')?.textContent).toBe('Ada Lovelace');
    expect(page.querySelector('.phone')?.textContent).toBe('+1 (415) 555-0101');
  });

  it('does not call the API when the form is empty', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    http.expectOne('/api/contacts').flush([]);

    fixture.componentInstance.save();

    http.expectNone({ method: 'POST' });
    expect(fixture.componentInstance.form.controls.email.touched).toBe(true);
  });
});
