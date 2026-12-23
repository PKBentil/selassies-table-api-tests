package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import com.selassies.apitests.support.Together;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.oldRouteBooking;
import static com.selassies.apitests.support.TestData.secondDinersBooking;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

// The promise that one table is never given to two parties at once. CF-01 and CF-02 are the tests
// the plan names as proof.
@Order(2)
@Severity(SeverityLevel.BLOCKER)
@DisplayName("No double bookings")
class DoubleBookingTest extends ApiTest {

    @Test
    @DisplayName("CF-01 A second diner can't take a table that is already booked")
    void aSecondDinerCannotTakeABookedTable() {
        // given a table that is booked
        int tableId = newTable();
        newReservation(tableId);
        List<Map<String, Object>> before = bookingsFor(tableId);
        assertThat(before, hasSize(1));

        // when another diner asks for the same time
        Response refused = reserve(tableId, newKey(), secondDinersBooking());

        // then they are refused, and the first booking hasn't changed
        refused.then().spec(apiError(409, "TABLE_ALREADY_BOOKED"));
        assertThat(bookingsFor(tableId), equalTo(before));
    }

    @Test
    @DisplayName("CF-02 When twenty diners want a table at the same moment, exactly one gets it")
    void whenTwentyDinersWantATableExactlyOneGetsIt() throws Exception {
        for (int round = 1; round <= Together.ROUNDS; round++) {
            // given a free table
            int tableId = newTable();

            // when twenty diners, each with their own key, ask for it at once
            List<Response> answers = Together.run(20, () -> reserveUnreported(tableId, newKey(), booking()));

            // then only one booking exists
            assertThat("Bookings for the table in round " + round, bookingsFor(tableId), hasSize(1));

            // and everyone else was told the table is taken
            List<Response> refused = answers.stream().filter(answer -> answer.statusCode() != 201).toList();
            assertThat("Diners refused in round " + round, refused, hasSize(19));
            refused.forEach(answer -> answer.then().spec(apiError(409, "TABLE_ALREADY_BOOKED")));
        }
    }

    @ParameterizedTest(name = "at {0}")
    @ValueSource(strings = {"17:01", "20:59"})
    @DisplayName("CF-03 A booking less than two hours from another is refused")
    void aBookingLessThanTwoHoursAwayIsRefused(String time) {
        int tableId = newTable();
        newReservation(tableId);

        Response refused = reserve(tableId, newKey(), with(secondDinersBooking(), "time", time));

        refused.then().spec(apiError(409, "TABLE_ALREADY_BOOKED"));
        assertThat(bookingsFor(tableId), hasSize(1));
    }

    @ParameterizedTest(name = "at {0}")
    @ValueSource(strings = {"17:00", "21:00"})
    @DisplayName("CF-04 A booking exactly two hours from another is accepted")
    void aBookingExactlyTwoHoursAwayIsAccepted(String time) {
        int tableId = newTable();
        newReservation(tableId);

        Response accepted = reserve(tableId, newKey(), with(secondDinersBooking(), "time", time));

        accepted.then().statusCode(201).body("time", equalTo(time + ":00"));
        assertThat(bookingsFor(tableId), hasSize(2));
    }

    @Test
    @DisplayName("CF-05 A booking doesn't block a different table")
    void aBookingDoesNotBlockADifferentTable() {
        newReservation(newTable());
        int otherTable = newTable();

        Response accepted = reserve(otherTable, newKey(), secondDinersBooking());

        accepted.then().statusCode(201).body("tableId", equalTo(otherTable));
    }

    @Test
    @DisplayName("CF-06 A cancelled booking frees the table for someone else")
    void aCancelledBookingFreesTheTable() {
        int tableId = newTable();
        int cancelled = newReservation(tableId);
        given().delete("/api/reservations/{id}", cancelled).then().statusCode(204);

        Response accepted = reserve(tableId, newKey(), secondDinersBooking());

        accepted.then().statusCode(201).body("guestName", equalTo("Kofi Boateng"));
        assertThat(bookingsFor(tableId), hasSize(1));
    }

    @Test
    @DisplayName("CF-07 A booking made through the old route blocks the table too")
    void anOldRouteBookingBlocksTheTable() {
        int tableId = newTable();
        given().contentType(ContentType.JSON).body(oldRouteBooking(tableId))
                .post("/api/reservations").then().statusCode(201);

        Response refused = reserve(tableId, newKey(), secondDinersBooking());

        refused.then().spec(apiError(409, "TABLE_ALREADY_BOOKED"));
        assertThat(bookingsFor(tableId), hasSize(1));
    }
}
