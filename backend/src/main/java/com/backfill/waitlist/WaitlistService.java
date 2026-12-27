package com.backfill.waitlist;

import com.backfill.catalog.Dentist;
import com.backfill.catalog.DentistRepository;
import com.backfill.catalog.Treatment;
import com.backfill.catalog.TreatmentRepository;
import com.backfill.common.ApiException;
import com.backfill.common.ClinicTime;
import com.backfill.common.ErrorCode;
import com.backfill.user.User;
import com.backfill.user.UserRepository;
import com.backfill.waitlist.WaitlistDtos.EntryResponse;
import com.backfill.waitlist.WaitlistDtos.JoinRequest;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class WaitlistService {

    private static final int MAX_ENTRIES = 10;

    private final WaitlistEntryRepository entries;
    private final OfferRepository offers;
    private final OfferService offerService;
    private final TreatmentRepository treatments;
    private final DentistRepository dentists;
    private final UserRepository users;
    private final Clock clock;

    WaitlistService(WaitlistEntryRepository entries, OfferRepository offers, OfferService offerService,
            TreatmentRepository treatments, DentistRepository dentists, UserRepository users, Clock clock) {
        this.entries = entries;
        this.offers = offers;
        this.offerService = offerService;
        this.treatments = treatments;
        this.dentists = dentists;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EntryResponse> activeEntriesOf(Long patientId) {
        return entries.findActive(patientId, today()).stream().map(EntryResponse::from).toList();
    }

    public EntryResponse join(Long patientId, JoinRequest request) {
        ClinicTime.days(request.dateFrom(), request.dateTo());
        if (request.dateTo().isBefore(today())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The dates are in the past");
        }
        Treatment treatment = treatments.findById(request.treatmentId()).filter(Treatment::isActive)
                .orElseThrow(() -> ApiException.notFound("Treatment"));
        Dentist dentist = request.dentistId() == null ? null
                : dentists.findById(request.dentistId()).orElseThrow(() -> ApiException.notFound("Dentist"));
        if (dentist != null && !dentist.offers(treatment)) {
            throw new ApiException(ErrorCode.TREATMENT_NOT_OFFERED, "The dentist does not offer this treatment");
        }

        // Locking the patient makes a double click see the entry created by the first one.
        User patient = users.findByIdForUpdate(patientId).orElseThrow(() -> ApiException.notFound("Patient"));
        List<WaitlistEntry> active = entries.findActive(patientId, today());
        if (active.stream().anyMatch(entry -> isSameWish(entry, request))) {
            throw new ApiException(ErrorCode.ALREADY_ON_WAITLIST, "You are already waiting for this treatment");
        }
        if (active.size() >= MAX_ENTRIES) {
            throw new ApiException(ErrorCode.WAITLIST_FULL, "You are already on the waitlist " + MAX_ENTRIES + " times");
        }
        return EntryResponse.from(entries.save(new WaitlistEntry(
                patient, treatment, dentist, request.dateFrom(), request.dateTo(), clock.instant())));
    }

    /** Leaving while an offer is open also declines it, so the slot moves on at once. */
    public void leave(Long patientId, Long entryId) {
        Optional<Long> pendingOffer = entries.findByIdAndPatientId(entryId, patientId).isEmpty()
                ? Optional.empty() : offers.findPendingIdOfEntry(entryId);
        pendingOffer.ifPresent(offerId -> offerService.decline(patientId, offerId));

        users.findByIdForUpdate(patientId);
        WaitlistEntry entry = entries.findByIdAndPatientId(entryId, patientId)
                .filter(e -> entries.isWaiting(e.getId()))
                .orElseThrow(() -> ApiException.notFound("Waitlist entry"));
        // An offer may have arrived before the lock. Declining it here would lock the dentist after the patient.
        if (offers.findPendingIdOfEntry(entryId).isPresent()) {
            throw new ApiException(ErrorCode.CONFLICT, "An offer has just arrived for this entry");
        }
        entry.leave();
    }

    private static boolean isSameWish(WaitlistEntry entry, JoinRequest request) {
        Long dentistId = entry.getDentist() == null ? null : entry.getDentist().getId();
        return entry.getTreatment().getId().equals(request.treatmentId())
                && Objects.equals(dentistId, request.dentistId())
                && !entry.getDateFrom().isAfter(request.dateTo())
                && !entry.getDateTo().isBefore(request.dateFrom());
    }

    private LocalDate today() {
        return ClinicTime.dateOf(clock.instant());
    }
}
