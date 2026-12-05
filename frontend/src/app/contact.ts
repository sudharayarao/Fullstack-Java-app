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

/** What the UI sends to create or update a contact (mirrors ContactRequest.java). */
export interface ContactRequest {
  firstName: string;
  lastName: string;
  email: string;
  phone: string;
}

/** The error body the API sends (RFC 9457 Problem Details, see GlobalExceptionHandler.java). */
export interface ApiProblem {
  status: number;
  title: string;
  detail: string;
  errors?: Record<string, string>;
}
