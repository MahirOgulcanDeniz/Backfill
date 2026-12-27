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
import com.backfill.waitlist.WaitlistDtos.WaitingResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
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

    @Transactional(readOnly = true)
    public List<WaitingResponse> waitingFor(LocalDate date) {
        ClinicTime.days(date, date); // rejects absurd dates
        Instant now = clock.instant();
        Map<Long, Offer> offerOfEntry = offers.findAllOpen(now).stream()
                .collect(Collectors.toMap(offer -> offer.getWaitlistEntry().getId(), offer -> offer));
        return entries.findWaiting(date).stream()
                .map(entry -> WaitingResponse.from(entry, offerOfEntry.get(entry.getId()), now))
                .toList();
    }

    public EntryResponse join(Long patientId, JoinRequest request) {
        ClinicTime.days(request.dateFrom(), request.dateTo()); // rejects reversed or absurd ranges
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

        // A double click has to see the entry created by the first one.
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

    // An open offer is declined, so the slot moves on.
    public void leave(Long patientId, Long entryId) {
        WaitlistEntry entry = entries.findByIdAndPatientId(entryId, patientId)
                .orElseThrow(() -> ApiException.notFound("Waitlist entry"));
        offers.findPendingIdOfEntry(entryId).ifPresent(offerId -> offerService.decline(patientId, offerId));

        users.findByIdForUpdate(patientId);
        if (!entries.isWaiting(entryId)) {
            throw ApiException.notFound("Waitlist entry");
        }
        // Too late to decline it here: the dentist has to be locked before the patient.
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
