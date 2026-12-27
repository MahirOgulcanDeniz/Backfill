import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { ClinicPipe } from '../../core/clinic-time';
import { Appointment } from '../../core/models';
import { StatusLabel } from '../../shared/status-label';

export type AppointmentAction = 'cancel' | 'no-show';

@Component({
  selector: 'app-appointment-dialog',
  imports: [ClinicPipe, MatButtonModule, MatDialogModule, StatusLabel],
  template: `
    <h2 mat-dialog-title>{{ appointment.patientName }}</h2>
    <mat-dialog-content>
      <p>{{ appointment.treatmentName }}, {{ appointment.dentistName }}</p>
      <p>
        {{ appointment.startsAt | clinic: 'day' }}, {{ appointment.startsAt | clinic: 'time' }} ile
        {{ appointment.endsAt | clinic: 'time' }} arası
      </p>
      <p><app-status-label [status]="appointment.status" /></p>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button matButton mat-dialog-close>Kapat</button>
      @if (appointment.status === 'BOOKED') {
        @if (started) {
          <button matButton="filled" mat-dialog-close="no-show">Gelmedi olarak işaretle</button>
        } @else {
          <button matButton="filled" mat-dialog-close="cancel">Randevuyu iptal et</button>
        }
      }
    </mat-dialog-actions>
  `,
})
export class AppointmentDialog {
  protected readonly appointment = inject<Appointment>(MAT_DIALOG_DATA);
  protected readonly started = new Date(this.appointment.startsAt) <= new Date();
}
