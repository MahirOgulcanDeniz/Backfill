package com.backfill.waitlist;

import java.time.Clock;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OfferExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(OfferExpiryJob.class);

    private final OfferRepository offers;
    private final OfferService offerService;
    private final Clock clock;

    OfferExpiryJob(OfferRepository offers, OfferService offerService, Clock clock) {
        this.offers = offers;
        this.offerService = offerService;
        this.clock = clock;
    }

    /** Each offer gets its own transaction, so one failure does not hold up the rest. */
    @Scheduled(initialDelay = 30, fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    public void expireDueOffers() {
        for (Long offerId : offers.findDueIds(clock.instant())) {
            try {
                offerService.expireIfDue(offerId);
            } catch (RuntimeException ex) {
                log.error("Could not expire offer {}", offerId, ex);
            }
        }
    }
}
