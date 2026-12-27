import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';
import { addDays, clinicToday } from '../core/clinic-time';
import { errorMessage } from '../core/errors';
import { DentistSummary, Treatment } from '../core/models';
import { DateField } from '../shared/date-field';

export interface WaitlistDialogData {
  treatment: Treatment;
  dentists: DentistSummary[];
  date: string;
}

@Component({
  selector: 'app-waitlist-dialog',
  imports: [DateField, MatButtonModule, MatDialogModule, MatFormFieldModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>{{ data.treatment.name }} için listeye gir</h2>
    <mat-dialog-content class="dialog-form">
      <app-date-field label="İlk gün" [(value)]="from" [min]="today" />
      <app-date-field label="Son gün (dahil)" [(value)]="to" [min]="from()" />
      <mat-form-field subscriptSizing="dynamic">
        <mat-label>Hekim</mat-label>
        <mat-select [value]="dentistId()" (valueChange)="dentistId.set($event)">
          <mat-option [value]="0">Herhangi bir hekim</mat-option>
          @for (dentist of data.dentists; track dentist.id) {
            <mat-option [value]="dentist.id">{{ dentist.fullName }}</mat-option>
          }
        </mat-select>
      </mat-form-field>
      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button matButton mat-dialog-close>Vazgeç</button>
      <button matButton="filled" [disabled]="busy() || from() > to()" (click)="join()">
        Listeye gir
      </button>
    </mat-dialog-actions>
  `,
})
export class WaitlistDialog {
  private readonly http = inject(HttpClient);
  private readonly dialogRef = inject<MatDialogRef<WaitlistDialog, boolean>>(MatDialogRef);
  protected readonly data = inject<WaitlistDialogData>(MAT_DIALOG_DATA);

  protected readonly today = clinicToday();
  protected readonly from = signal(this.data.date);
  protected readonly to = signal(addDays(this.data.date, 7));
  /** 0 stands for "any dentist"; a null option would leave the field looking empty. */
  protected readonly dentistId = signal(0);
  protected readonly busy = signal(false);
  protected readonly error = signal('');

  protected join(): void {
    this.busy.set(true);
    this.http
      .post('/api/waitlist', {
        treatmentId: this.data.treatment.id,
        dentistId: this.dentistId() || null,
        dateFrom: this.from(),
        dateTo: this.to(),
      })
      .subscribe({
        next: () => this.dialogRef.close(true),
        error: (error: unknown) => {
          this.busy.set(false);
          this.error.set(errorMessage(error));
        },
      });
  }
}
