package com.backfill.waitlist;

import com.backfill.appointment.Appointment;
import com.backfill.appointment.AppointmentRepository;
import com.backfill.catalog.Dentist;
import com.backfill.common.ClinicTime;
import com.backfill.common.TimeRange;
import com.backfill.config.BackfillProperties;
import com.backfill.schedule.DentistCalendar;
import com.backfill.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Holds a freed slot for the next suitable person on the waitlist.
 *
 * <p>Runs inside the transaction that frees the slot, with the dentist row already locked. There is
 * therefore no moment at which someone else could book the slot between the release and the new hold.
 */
@Component
public class SlotRefiller {

    /** Arbitrary but constant key for the advisory lock below. */
    private static final long QUEUE_LOCK = 7_225_345L;

    private final WaitlistEntryRepository entries;
    private final OfferRepository offers;
    private final AppointmentRepository appointments;
    private final UserRepository users;
    private final DentistCalendar calendar;
    private final JdbcTemplate jdbc;
    private final BackfillProperties properties;
    private final Clock clock;

    SlotRefiller(WaitlistEntryRepository entries, OfferRepository offers, AppointmentRepository appointments,
            UserRepository users, DentistCalendar calendar, JdbcTemplate jdbc, BackfillProperties properties,
            Clock clock) {
        this.entries = entries;
        this.offers = offers;
        this.appointments = appointments;
        this.users = users;
        this.calendar = calendar;
        this.jdbc = jdbc;
        this.properties = properties;
        this.clock = clock;
    }

    /** Does nothing when nobody is suitable or too little time is left; the slot is then open to everyone. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void offerToNext(Appointment source) {
        Instant now = clock.instant();
        if (source.getStartsAt().isBefore(now.plus(properties.minOfferLead()))) {
            return;
        }
        // The released slot must reach the database before a new row may take its place.
        appointments.flush();
        lockQueue();

        Dentist dentist = source.getDentist();
        List<WaitlistEntry> queue = entries.findQueue(dentist.getId(), ClinicTime.dateOf(source.getStartsAt()),
                source.getId(), source.getPatient().getId());
        for (WaitlistEntry entry : queue) {
            if (fits(source, dentist, entry) && isPatientFree(source, entry)) {
                Appointment held = appointments.saveAndFlush(Appointment.held(
                        dentist, entry.getPatient(), entry.getTreatment(), source.getStartsAt(), now));
                offers.save(new Offer(source, held, entry, now, now.plus(properties.offerTtl())));
                return;
            }
        }
    }

    /**
     * Refills for different dentists look at the same people. Taking turns keeps them from offering
     * one person two slots, and from deadlocking while they lock patients one after another.
     */
    private void lockQueue() {
        jdbc.execute("SELECT pg_advisory_xact_lock(" + QUEUE_LOCK + ")");
    }

    private boolean fits(Appointment source, Dentist dentist, WaitlistEntry entry) {
        TimeRange wanted = wantedRange(source, entry);
        return dentist.offers(entry.getTreatment())
                && source.range().contains(wanted)
                && calendar.isOpen(dentist.getId(), wanted)
                && !appointments.dentistHasActive(dentist.getId(), wanted.start(), wanted.end());
    }

    /** Checked under the patient's lock, because they may be booking or leaving the list right now. */
    private boolean isPatientFree(Appointment source, WaitlistEntry entry) {
        Long patientId = entry.getPatient().getId();
        TimeRange wanted = wantedRange(source, entry);
        users.findByIdForUpdate(patientId);
        return entries.isWaiting(entry.getId())
                && !offers.hasPending(patientId)
                && !appointments.patientHasActive(patientId, wanted.start(), wanted.end());
    }

    private static TimeRange wantedRange(Appointment source, WaitlistEntry entry) {
        return TimeRange.ofMinutes(source.getStartsAt(), entry.getTreatment().getDurationMinutes());
    }
}
