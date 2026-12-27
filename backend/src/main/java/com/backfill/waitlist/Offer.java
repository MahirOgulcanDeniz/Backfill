package com.backfill.waitlist;

import com.backfill.appointment.Appointment;
import com.backfill.common.ApiException;
import com.backfill.common.ErrorCode;
import com.backfill.user.User;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import java.time.Instant;

@Entity
public class Offer {

    public enum Status {
        PENDING,
        ACCEPTED,
        DECLINED,
        EXPIRED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_appointment_id")
    private Appointment source;

    @OneToOne(fetch = FetchType.LAZY)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    private WaitlistEntry waitlistEntry;

    @ManyToOne(fetch = FetchType.LAZY)
    private User patient;

    @Enumerated(EnumType.STRING)
    private Status status;

    private Instant createdAt;
    private Instant expiresAt;

    protected Offer() {
    }

    Offer(Appointment source, Appointment held, WaitlistEntry entry, Instant now, Instant expiresAt) {
        this.source = source;
        this.appointment = held;
        this.waitlistEntry = entry;
        this.patient = entry.getPatient();
        this.status = Status.PENDING;
        this.createdAt = now;
        this.expiresAt = expiresAt;
    }

    void accept(Instant now) {
        requirePending();
        if (isDue(now)) {
            throw new ApiException(ErrorCode.OFFER_EXPIRED, "The offer has expired");
        }
        status = Status.ACCEPTED;
        appointment.confirm();
        waitlistEntry.fulfil();
    }

    void decline() {
        requirePending();
        status = Status.DECLINED;
        appointment.release();
    }

    void expire() {
        requirePending();
        status = Status.EXPIRED;
        appointment.release();
    }

    boolean isPending() {
        return status == Status.PENDING;
    }

    boolean isDue(Instant now) {
        return !now.isBefore(expiresAt);
    }

    private void requirePending() {
        if (!isPending()) {
            throw new ApiException(status == Status.EXPIRED ? ErrorCode.OFFER_EXPIRED : ErrorCode.OFFER_NOT_PENDING,
                    "The offer is no longer open");
        }
    }

    public Long getId() {
        return id;
    }

    public Appointment getSource() {
        return source;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public WaitlistEntry getWaitlistEntry() {
        return waitlistEntry;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
