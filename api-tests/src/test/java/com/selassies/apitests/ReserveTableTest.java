package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Stream;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.MALFORMED_JSON;
import static com.selassies.apitests.support.TestData.UNKNOWN_ID;
import static com.selassies.apitests.support.TestData.UNREADABLE_ID;
import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.bookingDate;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.with;
import static com.selassies.apitests.support.TestData.yesterday;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.lessThan;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

@DisplayName("Reserve a table")
class ReserveTableTest extends ApiTest {

    private static final String RESERVE = "/api/tables/{tableId}/reservations";

    @Test
    @DisplayName("RV-01 Reserving a free table confirms it, and Location leads to it")
    void reservingAFreeTableConfirmsIt() {
        int tableId = newTable();
        Instant before = Instant.now();

        ValidatableResponse reserved = given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(booking())
        .when()
                .post(RESERVE, tableId)
        .then()
                .statusCode(201)
                .header("Idempotent-Replayed", nullValue())
                .body("tableId", equalTo(tableId))
                .body("date", equalTo(bookingDate()))
                .body("time", equalTo("19:00:00"))
                .body("partySize", equalTo(2))
                .body("guestName", equalTo("Ama Mensah"))
                .body("phone", equalTo("0244000111"))
                .body("status", equalTo("CONFIRMED"));

        // A minute either way, in case the API's clock and ours differ a little.
        Instant createdAt = Instant.parse(reserved.extract().path("createdAt"));
        assertThat(createdAt, allOf(greaterThan(before.minusSeconds(60)), lessThan(Instant.now().plusSeconds(60))));

        int id = reserved.extract().path("id");
        String location = reserved.header("Location", endsWith("/api/reservations/" + id))
                .extract().header("Location");

        given()
        .when()
                .get(location)
        .then()
                .statusCode(200)
                .body("id", equalTo(id))
                .body("tableId", equalTo(tableId))
                .body("guestName", equalTo("Ama Mensah"));
    }

    @Test
    @DisplayName("RV-02 A party that exactly fills the table is accepted")
    void aPartyThatExactlyFillsTheTableIsAccepted() {
        int tableId = newTable(4);

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(with(booking(), "partySize", 4))
        .when()
                .post(RESERVE, tableId)
        .then()
                .statusCode(201)
                .body("partySize", equalTo(4));
    }

    @Test
    @DisplayName("RV-03 One person too many for the table is refused")
    void onePersonTooManyIsRefused() {
        int tableId = newTable(4);

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(with(booking(), "partySize", 5))
        .when()
                .post(RESERVE, tableId)
        .then()
                .spec(apiError(422, "PARTY_TOO_LARGE"));
    }

    @Test
    @DisplayName("RV-04 An empty booking names every missing value")
    void anEmptyBookingNamesEveryMissingValue() {
        int tableId = newTable();

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(Map.of())
        .when()
                .post(RESERVE, tableId)
        .then()
                .spec(validationError("date", "time", "partySize", "guestName", "phone"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    @DisplayName("RV-05 One bad value is refused, and only that one is named")
    void oneBadValueIsRefused(String problem, String field, Object value) {
        int tableId = newTable();

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(with(booking(), field, value))
        .when()
                .post(RESERVE, tableId)
        .then()
                .spec(validationError(field));
    }

    static Stream<Arguments> oneBadValueIsRefused() {
        return Stream.of(
                arguments("a party of 0", "partySize", 0),
                arguments("a party of 21", "partySize", 21),
                arguments("a blank name", "guestName", " "),
                arguments("a name of 101 letters", "guestName", "a".repeat(101)),
                arguments("a phone number that is too short", "phone", "12345"),
                arguments("a date that can't be read", "date", "soon"));
    }

    @Test
    @DisplayName("RV-06 A date in the past is refused")
    void aDateInThePastIsRefused() {
        int tableId = newTable();

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(with(booking(), "date", yesterday()))
        .when()
                .post(RESERVE, tableId)
        .then()
                .spec(validationError("date"));
    }

    @Test
    @DisplayName("RV-07 Broken JSON is refused")
    void brokenJsonIsRefused() {
        int tableId = newTable();

        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(MALFORMED_JSON)
        .when()
                .post(RESERVE, tableId)
        .then()
                .spec(validationError());
    }

    @Test
    @DisplayName("RV-08 A table that doesn't exist gives 404")
    void anUnknownTableGives404() {
        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(booking())
        .when()
                .post(RESERVE, UNKNOWN_ID)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("RV-09 An unreadable table ID gives 400")
    void anUnreadableTableIdGives400() {
        given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(booking())
        .when()
                .post(RESERVE, UNREADABLE_ID)
        .then()
                .spec(validationError("tableId"));
    }
}
