package com.backfill.waitlist;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, Long> {

    /**
     * People who want this dentist and date, in queue order. Leaves out the patient who
     * cancelled and everyone who already had an offer for the same gap.
     */
    @Query("""
            select e from WaitlistEntry e join fetch e.treatment join fetch e.patient
            where e.status = WAITING
              and (e.dentist is null or e.dentist.id = :dentistId)
              and e.dateFrom <= :date and e.dateTo >= :date
              and e.patient.id <> :cancelledBy
              and not exists (
                  select o from Offer o
                  where o.source.id = :sourceId and o.patient = e.patient)
            order by e.createdAt, e.id""")
    List<WaitlistEntry> findQueue(Long dentistId, LocalDate date, Long sourceId, Long cancelledBy);

    @Query("select count(e) > 0 from WaitlistEntry e where e.id = :id and e.status = WAITING")
    boolean isWaiting(Long id);

    @Query("""
            select e from WaitlistEntry e join fetch e.treatment left join fetch e.dentist
            where e.patient.id = :patientId and e.status = WAITING and e.dateTo >= :today
            order by e.createdAt, e.id""")
    List<WaitlistEntry> findActive(Long patientId, LocalDate today);

    Optional<WaitlistEntry> findByIdAndPatientId(Long id, Long patientId);
}
