import { HttpClient, httpResource } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { RouterLink } from '@angular/router';
import { filter, interval, switchMap } from 'rxjs';
import { ClinicPipe, addDays, clinicToday } from '../../core/clinic-time';
import { loadError } from '../../core/errors';
import { Appointment, OpenHours, Waiting } from '../../core/models';
import { Notifier } from '../../core/notifier';
import { AppointmentAction, AppointmentDialog } from './appointment-dialog';
import { layoutDay } from './day-layout';

const REFRESH_INTERVAL_MS = 10_000;

@Component({
  selector: 'app-admin-day',
  imports: [ClinicPipe, MatButtonModule, RouterLink],
  templateUrl: './day.html',
  styleUrl: './day.scss',
})
export class AdminDay {
  private readonly http = inject(HttpClient);
  private readonly dialog = inject(MatDialog);
  private readonly notifier = inject(Notifier);

  protected readonly date = signal(clinicToday());
  private readonly openHours = httpResource<OpenHours[]>(
    () => `/api/admin/open-hours?date=${this.date()}`,
  );
  private readonly appointments = httpResource<Appointment[]>(
    () => `/api/admin/appointments?from=${this.date()}&to=${this.date()}`,
  );
  private readonly queue = httpResource<Waiting[]>(() => `/api/admin/waitlist?date=${this.date()}`);
  protected readonly error = computed(() =>
    loadError(this.openHours, this.appointments, this.queue),
  );

  protected readonly day = computed(() =>
    this.openHours.hasValue() && this.appointments.hasValue()
      ? layoutDay(this.openHours.value(), this.appointments.value())
      : null,
  );
  protected readonly waiting = computed(() => (this.queue.hasValue() ? this.queue.value() : []));
  protected readonly cancelled = computed(() =>
    this.appointments.hasValue()
      ? this.appointments.value().filter((a) => a.status === 'CANCELLED')
      : [],
  );

  // On phones only one dentist fits.
  protected readonly dentistId = linkedSignal<number | null, number | null>({
    source: () => this.day()?.columns[0]?.id ?? null,
    computation: (first, previous) =>
      this.day()?.columns.some((column) => column.id === previous?.value) ? previous!.value : first,
  });

  private readonly now = signal(Date.now());
  private readonly deadlines = computed(() => {
    const received = Date.now();
    return new Map(
      this.waiting().map((w) => [w.heldAppointmentId, received + (w.secondsLeft ?? 0) * 1000]),
    );
  });

  constructor() {
    interval(1000)
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.now.set(Date.now()));
    interval(REFRESH_INTERVAL_MS)
      .pipe(
        filter(() => !document.hidden),
        takeUntilDestroyed(),
      )
      .subscribe(() => this.reload());
  }

  protected move(days: number): void {
    this.date.update((date) => addDays(date, days));
  }

  protected showToday(): void {
    this.date.set(clinicToday());
  }

  protected timeLeft(appointment: Appointment): string {
    const deadline = this.deadlines().get(appointment.id) ?? 0;
    const seconds = Math.max(0, Math.ceil((deadline - this.now()) / 1000));
    return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
  }

  protected open(appointment: Appointment): void {
    this.dialog
      .open<AppointmentDialog, Appointment, AppointmentAction>(AppointmentDialog, {
        data: appointment,
      })
      .afterClosed()
      .pipe(
        filter((action) => !!action),
        switchMap((action) =>
          this.http.post(`/api/admin/appointments/${appointment.id}/${action}`, null),
        ),
      )
      .subscribe({
        next: () => this.reload(),
        error: (error: unknown) => {
          this.notifier.error(error);
          this.reload();
        },
      });
  }

  private reload(): void {
    this.appointments.reload();
    this.queue.reload();
  }
}
