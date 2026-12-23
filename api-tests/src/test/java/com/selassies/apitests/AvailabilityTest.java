package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.bookingDate;
import static com.selassies.apitests.support.TestData.with;
import static com.selassies.apitests.support.TestData.yesterday;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.params.provider.Arguments.arguments;

@DisplayName("Free tables")
class AvailabilityTest extends ApiTest {

    private static final String SEARCH = "/api/tables/availability";

    @Test
    @DisplayName("AV-01 The search offers only tables that are big enough, smallest first")
    void offersOnlyTablesThatAreBigEnoughSmallestFirst() {
        int small = newTable(2);
        int medium = newTable(4);
        int large = newTable(6);

        List<Integer> seats = given()
                .queryParams(with(search(), "partySize", 3))
        .when()
                .get(SEARCH)
        .then()
                .statusCode(200)
                .body("id", hasItems(medium, large))
                .body("id", not(hasItem(small)))
                .extract().path("seats");

        assertThat(seats, equalTo(seats.stream().sorted().toList()));
    }

    @Test
    @DisplayName("AV-02 A reserved table is not offered for the same time")
    void aReservedTableIsNotOffered() {
        int tableId = newTable();
        newReservation(tableId);

        given()
                .queryParams(search())
        .when()
                .get(SEARCH)
        .then()
                .statusCode(200)
                .body("id", not(hasItem(tableId)));
    }

    @Test
    @DisplayName("AV-03 A table is offered again once its booking is cancelled")
    void aTableIsOfferedAgainAfterACancellation() {
        int tableId = newTable();
        int reservationId = newReservation(tableId);
        given().delete("/api/reservations/{id}", reservationId).then().statusCode(204);

        given()
                .queryParams(search())
        .when()
                .get(SEARCH)
        .then()
                .statusCode(200)
                .body("id", hasItem(tableId));
    }

    @Test
    @DisplayName("AV-04 A search without any values names each missing one")
    void aSearchWithoutValuesNamesEachOne() {
        given()
        .when()
                .get(SEARCH)
        .then()
                .spec(validationError("date", "time", "partySize"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    @DisplayName("AV-05 A search with one bad value is refused, and only that one is named")
    void oneBadValueIsRefused(String problem, String field, Object value) {
        given()
                .queryParams(with(search(), field, value))
        .when()
                .get(SEARCH)
        .then()
                .spec(validationError(field));
    }

    static Stream<Arguments> oneBadValueIsRefused() {
        return Stream.of(
                arguments("a party of 0", "partySize", 0),
                arguments("a party of 21", "partySize", 21),
                arguments("a date in the past", "date", yesterday()));
    }

    // The same date and time as the standard booking.
    private static Map<String, Object> search() {
        return Map.of("date", bookingDate(), "time", "19:00", "partySize", 2);
    }
}
