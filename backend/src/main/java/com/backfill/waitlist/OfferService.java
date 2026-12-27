package com.backfill.waitlist;

import com.backfill.catalog.DentistRepository;
import com.backfill.common.ApiException;
import com.backfill.common.TimeRange;
import com.backfill.waitlist.WaitlistDtos.OfferResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Answers to offers. Accepting, declining and expiring all lock the dentist row before reading the
 * offer, so when they race the first one wins and the others see the new status.
 */
@Service
@Transactional
public class OfferService {

    private final OfferRepository offers;
    private final DentistRepository dentists;
    private final SlotRefiller refiller;
    private final Clock clock;

    OfferService(OfferRepository offers, DentistRepository dentists, SlotRefiller refiller, Clock clock) {
        this.offers = offers;
        this.dentists = dentists;
        this.refiller = refiller;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<OfferResponse> openOffersOf(Long patientId) {
        Instant now = clock.instant();
        return offers.findOpen(patientId, now).stream().map(offer -> OfferResponse.from(offer, now)).toList();
    }

    public void accept(Long patientId, Long offerId) {
        lockAndLoad(offerId, offers.findDentistIdOfPatient(offerId, patientId)).accept(clock.instant());
    }

    public void decline(Long patientId, Long offerId) {
        Offer offer = lockAndLoad(offerId, offers.findDentistIdOfPatient(offerId, patientId));
        offer.decline();
        refiller.offerToNext(offer.getSource());
    }

    /** Skips offers that were answered in the meantime. */
    public void expireIfDue(Long offerId) {
        Offer offer = lockAndLoad(offerId, offers.findDentistId(offerId));
        if (offer.isPending() && offer.isDue(clock.instant())) {
            offer.expire();
            refiller.offerToNext(offer.getSource());
        }
    }

    /** Called with the dentist already locked and the time off saved, so only what is still open is offered again. */
    public void withdrawDuring(Long dentistId, TimeRange timeOff) {
        for (Offer offer : offers.findPendingDuring(dentistId, timeOff.start(), timeOff.end())) {
            offer.expire();
            refiller.offerToNext(offer.getSource());
        }
    }

    private Offer lockAndLoad(Long offerId, Optional<Long> dentistId) {
        dentistId.flatMap(dentists::findByIdForUpdate).orElseThrow(() -> ApiException.notFound("Offer"));
        return offers.findById(offerId).orElseThrow(() -> ApiException.notFound("Offer"));
    }
}
