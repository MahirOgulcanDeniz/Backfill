package com.backfill.waitlist;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

public final class WaitlistDtos {

    private WaitlistDtos() {
    }

    public record JoinRequest(
            @NotNull Long treatmentId, Long dentistId, @NotNull LocalDate dateFrom, @NotNull LocalDate dateTo) {
    }

    public record EntryResponse(
            Long id, String treatmentName, String dentistName, LocalDate dateFrom, LocalDate dateTo) {

        static EntryResponse from(WaitlistEntry entry) {
            return new EntryResponse(entry.getId(), entry.getTreatment().getName(),
                    entry.getDentist() == null ? null : entry.getDentist().getFullName(),
                    entry.getDateFrom(), entry.getDateTo());
        }
    }

    // The last three are null unless a slot is being held for this person.
    public record WaitingResponse(Long id, String patientName, String treatmentName, String dentistName,
            Long heldAppointmentId, Instant offeredSlot, Long secondsLeft) {

        static WaitingResponse from(WaitlistEntry entry, Offer offer, Instant now) {
            return new WaitingResponse(entry.getId(), entry.getPatient().getFullName(),
                    entry.getTreatment().getName(),
                    entry.getDentist() == null ? null : entry.getDentist().getFullName(),
                    offer == null ? null : offer.getAppointment().getId(),
                    offer == null ? null : offer.getAppointment().getStartsAt(),
                    offer == null ? null : Duration.between(now, offer.getExpiresAt()).toSeconds());
        }
    }

    // secondsLeft, because the browser's clock may be wrong
    public record OfferResponse(Long id, String treatmentName, String dentistName, Instant startsAt, Instant endsAt,
            long secondsLeft) {

        static OfferResponse from(Offer offer, Instant now) {
            var appointment = offer.getAppointment();
            return new OfferResponse(offer.getId(), appointment.getTreatment().getName(),
                    appointment.getDentist().getFullName(), appointment.getStartsAt(), appointment.getEndsAt(),
                    Duration.between(now, offer.getExpiresAt()).toSeconds());
        }
    }
}
