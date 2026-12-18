package ui.connected;

import java.time.LocalDate;

/** Validated reservation search criteria. */
record StayQuery(LocalDate in, LocalDate out, int guests) {
    long nights() {
        return java.time.temporal.ChronoUnit.DAYS.between(in, out);
    }
}
