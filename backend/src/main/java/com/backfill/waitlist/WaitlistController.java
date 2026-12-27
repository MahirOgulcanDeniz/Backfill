package com.backfill.waitlist;

import com.backfill.auth.CurrentUserId;
import com.backfill.waitlist.WaitlistDtos.EntryResponse;
import com.backfill.waitlist.WaitlistDtos.JoinRequest;
import com.backfill.waitlist.WaitlistDtos.OfferResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class WaitlistController {

    private final WaitlistService waitlist;
    private final OfferService offers;

    WaitlistController(WaitlistService waitlist, OfferService offers) {
        this.waitlist = waitlist;
        this.offers = offers;
    }

    @GetMapping("/waitlist")
    List<EntryResponse> myEntries(@CurrentUserId Long patientId) {
        return waitlist.activeEntriesOf(patientId);
    }

    @PostMapping("/waitlist")
    @ResponseStatus(HttpStatus.CREATED)
    EntryResponse join(@CurrentUserId Long patientId, @Valid @RequestBody JoinRequest request) {
        return waitlist.join(patientId, request);
    }

    @DeleteMapping("/waitlist/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@CurrentUserId Long patientId, @PathVariable Long id) {
        waitlist.leave(patientId, id);
    }

    @GetMapping("/offers")
    List<OfferResponse> myOffers(@CurrentUserId Long patientId) {
        return offers.openOffersOf(patientId);
    }

    @PostMapping("/offers/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(@CurrentUserId Long patientId, @PathVariable Long id) {
        offers.accept(patientId, id);
    }

    @PostMapping("/offers/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@CurrentUserId Long patientId, @PathVariable Long id) {
        offers.decline(patientId, id);
    }
}
