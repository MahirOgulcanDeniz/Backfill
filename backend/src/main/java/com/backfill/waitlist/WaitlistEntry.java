package com.backfill.waitlist;

import com.backfill.catalog.Dentist;
import com.backfill.catalog.Treatment;
import com.backfill.user.User;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.time.LocalDate;

@Entity
public class WaitlistEntry {

    public enum Status {
        WAITING,
        FULFILLED,
        LEFT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    private User patient;

    @ManyToOne(fetch = FetchType.LAZY)
    private Treatment treatment;

    /** Null means any dentist. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Dentist dentist;

    private LocalDate dateFrom;
    private LocalDate dateTo;

    @Enumerated(EnumType.STRING)
    private Status status;

    private Instant createdAt;

    protected WaitlistEntry() {
    }

    public WaitlistEntry(User patient, Treatment treatment, Dentist dentist, LocalDate dateFrom, LocalDate dateTo,
            Instant now) {
        this.patient = patient;
        this.treatment = treatment;
        this.dentist = dentist;
        this.dateFrom = dateFrom;
        this.dateTo = dateTo;
        this.status = Status.WAITING;
        this.createdAt = now;
    }

    void fulfil() {
        status = Status.FULFILLED;
    }

    void leave() {
        status = Status.LEFT;
    }

    public Long getId() {
        return id;
    }

    public User getPatient() {
        return patient;
    }

    public Treatment getTreatment() {
        return treatment;
    }

    public Dentist getDentist() {
        return dentist;
    }

    public LocalDate getDateFrom() {
        return dateFrom;
    }

    public LocalDate getDateTo() {
        return dateTo;
    }
}
