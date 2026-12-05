import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Contact, ContactRequest } from './contact';

/**
 * Talks to the Spring Boot API. Every URL is relative ("/api/..."):
 * the browser sends it to the server that served the page, and that server
 * (the Node.js server in Docker, or `ng serve` locally) forwards it to
 * Spring Boot. So the UI never needs to know where the API lives, and there
 * are no CORS problems.
 */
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
