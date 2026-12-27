import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { WorkingHours } from '../../core/models';
import { AdminWorkingHours } from './working-hours';

const monday = (startTime: string): WorkingHours => ({
  intervals: [{ dayOfWeek: 'MONDAY', startTime, endTime: '17:00:00' }],
  affectedAppointments: [],
});

describe('AdminWorkingHours', () => {
  it('does not show saved hours under a dentist picked in the meantime', async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const fixture = TestBed.createComponent(AdminWorkingHours);
    const backend = TestBed.inject(HttpTestingController);
    const page = fixture.componentInstance as unknown as {
      dentistId: { set(id: number): void };
      days(): { intervals: { startTime: string }[] }[];
      save(): void;
    };
    const settle = async () => {
      await new Promise((resolve) => setTimeout(resolve));
      fixture.detectChanges();
    };
    fixture.detectChanges();
    const dentists = [1, 2].map((id) => ({ id, fullName: `Dr. ${id}` }));
    backend.expectOne('/api/admin/dentists').flush(dentists);
    await settle();
    backend.expectOne('/api/admin/dentists/1/working-hours').flush(monday('08:00:00'));
    await settle();

    page.save();
    const saving = backend.expectOne('/api/admin/dentists/1/working-hours');
    page.dentistId.set(2);
    fixture.detectChanges();
    backend.expectOne('/api/admin/dentists/2/working-hours').flush(monday('10:00:00'));
    await settle();
    saving.flush(monday('08:00:00'));
    await settle();

    expect(page.days()[0].intervals[0].startTime).toBe('10:00');
  });
});
