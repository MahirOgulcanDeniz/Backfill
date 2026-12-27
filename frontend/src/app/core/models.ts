export type Role = 'PATIENT' | 'ADMIN';
export type AppointmentStatus = 'HELD' | 'BOOKED' | 'CANCELLED' | 'RELEASED' | 'NO_SHOW';
export type DayOfWeek =
  'MONDAY' | 'TUESDAY' | 'WEDNESDAY' | 'THURSDAY' | 'FRIDAY' | 'SATURDAY' | 'SUNDAY';

export interface Session {
  token: string;
  expiresAt: string;
  fullName: string;
  role: Role;
}

export interface Treatment {
  id: number;
  name: string;
  durationMinutes: number;
  active: boolean;
}

export interface DentistSummary {
  id: number;
  fullName: string;
}

export interface Dentist extends DentistSummary {
  active: boolean;
  treatmentIds: number[];
}

export interface Slot {
  startsAt: string;
  endsAt: string;
}

export interface Appointment extends Slot {
  id: number;
  dentistId: number;
  dentistName: string;
  patientName: string;
  treatmentName: string;
  status: AppointmentStatus;
}

export interface OpenHours {
  dentistId: number;
  dentistName: string;
  ranges: Slot[];
}

export interface Waiting {
  id: number;
  patientName: string;
  treatmentName: string;
  dentistName: string | null;
  heldAppointmentId: number | null;
  offeredSlot: string | null;
  secondsLeft: number | null;
}

export interface WorkingInterval {
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
}

export interface WorkingHours {
  intervals: WorkingInterval[];
  affectedAppointments: Appointment[];
}

export interface TimeOff extends Slot {
  id: number;
  reason: string | null;
}

export interface WaitlistEntry {
  id: number;
  treatmentName: string;
  dentistName: string | null;
  dateFrom: string;
  dateTo: string;
}

export interface Offer extends Slot {
  id: number;
  treatmentName: string;
  dentistName: string;
  secondsLeft: number;
}

export interface Occupancy {
  bookedMinutes: number;
  workingMinutes: number;
  rate: number | null;
}

export interface Report {
  occupancy: Occupancy;
  dentists: { dentistId: number; fullName: string; occupancy: Occupancy }[];
  days: { day: DayOfWeek; appointments: number }[];
  hours: { hour: number; appointments: number }[];
  cancelled: number;
  cancellationRate: number | null;
  recovered: number;
  recoveryRate: number | null;
}

export const dayNames: [DayOfWeek, string][] = [
  ['MONDAY', 'Pazartesi'],
  ['TUESDAY', 'Salı'],
  ['WEDNESDAY', 'Çarşamba'],
  ['THURSDAY', 'Perşembe'],
  ['FRIDAY', 'Cuma'],
  ['SATURDAY', 'Cumartesi'],
  ['SUNDAY', 'Pazar'],
];
