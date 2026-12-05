import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ContactService } from './contact.service';

/** Checks that each service method calls the right URL with the right HTTP verb. */
describe('ContactService', () => {
  let service: ContactService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ContactService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify()); // fails if a request was made that no test expected

  it('lists contacts, sending the search term as ?q=', () => {
    service.list('  ada ').subscribe((list) => expect(list.length).toBe(0));
    const req = http.expectOne('/api/contacts?q=ada');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('creates with POST, updates with PUT and deletes with DELETE', () => {
    const body = { firstName: 'Ada', lastName: 'Lovelace', email: 'ada@example.com', phone: '4155550101' };

    service.create(body).subscribe();
    const post = http.expectOne('/api/contacts');
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual(body);
    post.flush({});

    service.update(7, body).subscribe();
    expect(http.expectOne('/api/contacts/7').request.method).toBe('PUT');

    service.delete(7).subscribe();
    expect(http.expectOne((r) => r.method === 'DELETE' && r.url === '/api/contacts/7')).toBeTruthy();
  });
});
