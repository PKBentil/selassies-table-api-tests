package com.selassies.apitests.support;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

// The standard test data from section 5 of the test plan. Bodies are maps so that a test can also
// send values of the wrong type.
public final class TestData {

    public static final int UNKNOWN_ID = 999_999_999;
    public static final String UNREADABLE_ID = "abc";
    public static final String MALFORMED_JSON = "{";

    private static final ZoneId RESTAURANT_TIME = ZoneId.of("Africa/Accra");

    private TestData() { }

    public static Map<String, Object> table() {
        return Map.of("label", "QA table", "seats", 4, "area", "QA");
    }

    public static Map<String, Object> booking() {
        return Map.of("date", bookingDate(), "time", "19:00", "partySize", 2,
                "guestName", "Ama Mensah", "phone", "024 400 0111");
    }

    // Another person who wants the same table at the same time.
    public static Map<String, Object> secondDinersBooking() {
        return with(with(booking(), "guestName", "Kofi Boateng"), "phone", "024 400 0222");
    }

    // The original routes take the table in the body, not in the address.
    public static Map<String, Object> oldRouteBooking(int tableId) { return with(booking(), "tableId", tableId); }

    // A copy with one value changed.
    public static Map<String, Object> with(Map<String, Object> body, String field, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(body);
        copy.put(field, value);
        return copy;
    }

    // Worked out on each run: a fixed date would one day be in the past.
    public static String bookingDate() { return LocalDate.now(RESTAURANT_TIME).plusDays(30).toString(); }

    public static String yesterday() { return LocalDate.now(RESTAURANT_TIME).minusDays(1).toString(); }

    // One per booking attempt. Send the same one again only to test a retry.
    public static String newKey() { return UUID.randomUUID().toString(); }
}
