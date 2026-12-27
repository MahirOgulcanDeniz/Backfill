package com.backfill.appointment;

public enum AppointmentStatus {
    // waiting for an answer to a waitlist offer
    HELD,
    BOOKED,
    CANCELLED,
    // offer declined or expired
    RELEASED,
    NO_SHOW
}
