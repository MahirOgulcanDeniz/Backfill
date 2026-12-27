import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideNativeDateAdapter } from '@angular/material/core';
import { AdminTimeOff } from './time-off';

describe('AdminTimeOff', () => {
  it('sends one request for a double click', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideNativeDateAdapter()],
    });
    const fixture = TestBed.createComponent(AdminTimeOff);
    const backend = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    backend.expectOne('/api/admin/dentists').flush([{ id: 1, fullName: 'Dr. A' }]);
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();

    const button: HTMLButtonElement = fixture.nativeElement.querySelector(
      'button[matButton=filled]',
    );
    button.click();
    button.click();

    backend.expectOne({ method: 'POST', url: '/api/admin/dentists/1/time-off' });
  });
});
