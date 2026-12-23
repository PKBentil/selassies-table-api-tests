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

import java.util.List;
import java.util.Map;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.secondDinersBooking;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

// The promise that a repeated request never makes a second reservation. RT-01 and RT-02 are the
// tests the plan names as proof.
@Order(1)
@Severity(SeverityLevel.BLOCKER)
@DisplayName("Safe to retry")
class SafeRetryTest extends ApiTest {

    private static final String REPLAYED = "Idempotent-Replayed";

    @Test
    @DisplayName("RT-01 Sending the same request twice makes one reservation")
    void sendingTheSameRequestTwiceMakesOneReservation() {
        // given a booking that worked
        int tableId = newTable();
        String key = newKey();
        Response first = reserve(tableId, key, booking());
        first.then().statusCode(201).header(REPLAYED, nullValue());

        // when the same request is sent again
        Response second = reserve(tableId, key, booking());

        // then the first answer comes back, marked as a repeat
        second.then().statusCode(201).header(REPLAYED, equalTo("true"))
                .header("Location", equalTo(first.header("Location")));
        assertThat(second.<Map<String, Object>>path("$"), equalTo(first.<Map<String, Object>>path("$")));

        // and only one reservation was ever made
        assertThat(bookingsFor(tableId), hasSize(1));
        given()
        .when()
                .get("/api/reservations/{id}/history", first.<Integer>path("id"))
        .then()
                .statusCode(200)
                .body("type", contains("CREATED"));
    }

    @Test
    @DisplayName("RT-02 Twenty copies of a request at the same moment make one reservation")
    void twentyCopiesAtTheSameMomentMakeOneReservation() throws Exception {
        for (int round = 1; round <= Together.ROUNDS; round++) {
            // given one booking attempt
            int tableId = newTable();
            String key = newKey();

            // when it arrives twenty times at once
            List<Response> answers = Together.run(20, () -> reserveUnreported(tableId, key, booking()));

            // then only one reservation exists
            List<Map<String, Object>> bookings = bookingsFor(tableId);
            assertThat("Reservations made in round " + round, bookings, hasSize(1));

            // and every answer is about that one, with only the first not marked as a repeat
            assertThat("Statuses in round " + round,
                    answers.stream().map(Response::statusCode).toList(), everyItem(equalTo(201)));
            assertThat("Reservation IDs in round " + round,
                    answers.stream().map(answer -> answer.path("id")).toList(),
                    everyItem(equalTo(bookings.getFirst().get("id"))));
            assertThat("Answers not marked as a repeat in round " + round,
                    answers.stream().filter(answer -> answer.header(REPLAYED) == null).count(), equalTo(1L));
        }
    }

    @Test
    @DisplayName("RT-03 A key can't be reused for a different booking")
    void aKeyCannotBeReusedForADifferentBooking() {
        // given a booking made with a key
        int tableId = newTable();
        String key = newKey();
        reserve(tableId, key, booking()).then().statusCode(201);
        List<Map<String, Object>> before = bookingsFor(tableId);

        // when the same key arrives with a different party size
        Response reused = reserve(tableId, key, with(booking(), "partySize", 3));

        // then it is refused, and the first booking hasn't changed
        reused.then().spec(apiError(422, "IDEMPOTENCY_KEY_REUSED"));
        assertThat(bookingsFor(tableId), equalTo(before));
    }

    @Test
    @DisplayName("RT-04 A retry still counts when the phone number is spaced differently")
    void aRetryCountsWhenThePhoneIsSpacedDifferently() {
        // given a booking with spaces in the phone number
        int tableId = newTable();
        String key = newKey();
        int id = reserve(tableId, key, booking()).then().statusCode(201).extract().path("id");

        // when it is repeated without the spaces
        Response retry = reserve(tableId, key, with(booking(), "phone", "0244000111"));

        // then it is the same booking
        retry.then().statusCode(201).header(REPLAYED, equalTo("true")).body("id", equalTo(id));
        assertThat(bookingsFor(tableId), hasSize(1));
    }

    @Test
    @DisplayName("RT-05 A refused request can succeed when it is retried later")
    void aRefusedRequestCanSucceedLater() {
        // given a second diner who was refused, and a first diner who then cancels
        int tableId = newTable();
        int firstDiner = newReservation(tableId);
        String key = newKey();
        reserve(tableId, key, secondDinersBooking()).then().spec(apiError(409, "TABLE_ALREADY_BOOKED"));
        given().delete("/api/reservations/{id}", firstDiner).then().statusCode(204);

        // when the second diner tries again with the same key
        Response retry = reserve(tableId, key, secondDinersBooking());

        // then they get the table, because refusals aren't remembered
        retry.then().statusCode(201).header(REPLAYED, nullValue())
                .body("id", not(equalTo(firstDiner)))
                .body("guestName", equalTo("Kofi Boateng"));
    }

    @Test
    @DisplayName("RT-06 A request without a key is refused and books nothing")
    void aRequestWithoutAKeyIsRefused() {
        int tableId = newTable();

        given()
                .contentType(ContentType.JSON)
                .body(booking())
        .when()
                .post("/api/tables/{tableId}/reservations", tableId)
        .then()
                .spec(apiError(400, "IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key"));

        assertThat(bookingsFor(tableId), empty());
    }

    @Test
    @DisplayName("RT-07 A key that isn't a UUID is refused and books nothing")
    void aKeyThatIsNotAUuidIsRefused() {
        int tableId = newTable();

        reserve(tableId, "not-a-uuid", booking())
                .then().spec(apiError(400, "IDEMPOTENCY_KEY_INVALID", "Idempotency-Key"));

        assertThat(bookingsFor(tableId), empty());
    }
}
