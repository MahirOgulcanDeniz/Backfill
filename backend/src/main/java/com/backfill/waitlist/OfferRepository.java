package com.backfill.waitlist;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    @Query("select o.appointment.dentist.id from Offer o where o.id = :id")
    Optional<Long> findDentistId(Long id);

    @Query("select o.appointment.dentist.id from Offer o where o.id = :id and o.patient.id = :patientId")
    Optional<Long> findDentistIdOfPatient(Long id, Long patientId);

    @Query("select count(o) > 0 from Offer o where o.patient.id = :patientId and o.status = PENDING")
    boolean hasPending(Long patientId);

    @Query("select o.id from Offer o where o.waitlistEntry.id = :entryId and o.status = PENDING")
    Optional<Long> findPendingIdOfEntry(Long entryId);

    @Query("select o.id from Offer o where o.status = PENDING and o.expiresAt <= :now order by o.expiresAt, o.id")
    List<Long> findDueIds(Instant now);

    @Query("""
            select o from Offer o
            join fetch o.appointment a join fetch a.dentist join fetch a.treatment
            where o.patient.id = :patientId and o.status = PENDING and o.expiresAt > :now""")
    List<Offer> findOpen(Long patientId, Instant now);
}
