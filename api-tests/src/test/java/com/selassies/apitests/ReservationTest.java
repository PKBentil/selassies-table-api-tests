package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.ResponseSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.Errors.defaultError;
import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.MALFORMED_JSON;
import static com.selassies.apitests.support.TestData.UNKNOWN_ID;
import static com.selassies.apitests.support.TestData.UNREADABLE_ID;
import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.bookingDate;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.oldRouteBooking;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;

@DisplayName("Reservations")
class ReservationTest extends ApiTest {

    @Test
    @DisplayName("RS-01 The list of reservations includes a new one")
    void theListIncludesANewReservation() {
        int id = newReservation(newTable());

        given()
        .when()
                .get("/api/reservations")
        .then()
                .statusCode(200)
                .body("id", hasItem(id));
    }

    @Test
    @DisplayName("RS-02 Listing one date leaves out other dates")
    void listingOneDateLeavesOutOtherDates() {
        int tableId = newTable();
        int wanted = newReservation(tableId);
        String nextDay = LocalDate.parse(bookingDate()).plusDays(1).toString();
        int other = reserve(tableId, newKey(), with(booking(), "date", nextDay))
                .then().statusCode(201).extract().path("id");

        given()
                .queryParam("date", bookingDate())
        .when()
                .get("/api/reservations")
        .then()
                .statusCode(200)
                .body("id", hasItem(wanted))
                .body("id", not(hasItem(other)))
                .body("date", everyItem(equalTo(bookingDate())));
    }

    @Test
    @DisplayName("RS-03 Listing an unreadable date gives 400")
    void listingAnUnreadableDateGives400() {
        given()
                .queryParam("date", "soon")
        .when()
                .get("/api/reservations")
        .then()
                .spec(defaultError("/api/reservations"));
    }

    @Test
    @DisplayName("RS-04 Fetching a reservation returns its details")
    void fetchingAReservationReturnsItsDetails() {
        int tableId = newTable();
        int id = newReservation(tableId);

        given()
        .when()
                .get("/api/reservations/{id}", id)
        .then()
                .spec(isReservation(id, asBooked(tableId)));
    }

    @Test
    @DisplayName("RS-05 Fetching a reservation that doesn't exist gives 404")
    void fetchingAnUnknownReservationGives404() {
        given()
        .when()
                .get("/api/reservations/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-06 Fetching a reservation with an unreadable ID gives 400")
    void fetchingAnUnreadableReservationIdGives400() {
        given()
        .when()
                .get("/api/reservations/{id}", UNREADABLE_ID)
        .then()
                .spec(defaultError("/api/reservations/" + UNREADABLE_ID));
    }

    @Test
    @DisplayName("RS-07 The old create route still works, and points to its replacement")
    void theOldCreateRouteStillWorks() {
        int tableId = newTable();

        ValidatableResponse created = given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(tableId))
        .when()
                .post("/api/reservations")
        .then()
                .statusCode(201)
                .header("Deprecation", matchesPattern("@\\d+"))
                .header("Sunset", endsWith("GMT"))
                .header("Link", allOf(containsString("</api/tables/" + tableId + "/reservations>"),
                        containsString("successor-version")));

        int id = created.extract().path("id");
        String location = created.header("Location", endsWith("/api/reservations/" + id))
                .extract().header("Location");

        given()
        .when()
                .get(location)
        .then()
                // This route keeps the phone number exactly as it was typed.
                .spec(isReservation(id, with(asBooked(tableId), "phone", "024 400 0111")));
    }

    @Test
    @DisplayName("RS-08 The old create route names each bad value")
    void theOldCreateRouteNamesEachBadValue() {
        Map<String, Object> bad = with(with(with(oldRouteBooking(newTable()),
                "guestName", ""), "phone", ""), "partySize", 0);

        given()
                .contentType(ContentType.JSON)
                .body(bad)
        .when()
                .post("/api/reservations")
        .then()
                .spec(validationError("guestName", "phone", "partySize"));
    }

    @Test
    @DisplayName("RS-09 The old create route refuses broken JSON")
    void theOldCreateRouteRefusesBrokenJson() {
        given()
                .contentType(ContentType.JSON)
                .body(MALFORMED_JSON)
        .when()
                .post("/api/reservations")
        .then()
                .spec(defaultError("/api/reservations"));
    }

    @Test
    @DisplayName("RS-10 The old create route gives 404 for a table that doesn't exist")
    void theOldCreateRouteGives404ForAnUnknownTable() {
        given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(UNKNOWN_ID))
        .when()
                .post("/api/reservations")
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-11 Changing a reservation replaces its details, and the change is kept")
    void changingAReservationReplacesItsDetails() {
        int tableId = newTable();
        int id = newReservation(tableId);
        Map<String, Object> change = with(with(with(oldRouteBooking(tableId),
                "time", "18:00"), "partySize", 3), "guestName", "Ama M. Mensah");
        Map<String, Object> changed = with(with(change, "time", "18:00:00"), "phone", "024 400 0111");

        given()
                .contentType(ContentType.JSON)
                .body(change)
        .when()
                .put("/api/reservations/{id}", id)
        .then()
                .spec(isReservation(id, changed));

        given()
        .when()
                .get("/api/reservations/{id}", id)
        .then()
                .spec(isReservation(id, changed));
    }

    @Test
    @DisplayName("RS-12 Changing a reservation to a party of 0 is refused and changes nothing")
    void changingToAPartyOfNoneIsRefused() {
        int tableId = newTable();
        int id = newReservation(tableId);

        given()
                .contentType(ContentType.JSON)
                .body(with(oldRouteBooking(tableId), "partySize", 0))
        .when()
                .put("/api/reservations/{id}", id)
        .then()
                .spec(validationError("partySize"));

        given()
        .when()
                .get("/api/reservations/{id}", id)
        .then()
                .spec(isReservation(id, asBooked(tableId)));
    }

    @Test
    @DisplayName("RS-13 Changing a reservation with broken JSON is refused")
    void changingWithBrokenJsonIsRefused() {
        int id = newReservation(newTable());

        given()
                .contentType(ContentType.JSON)
                .body(MALFORMED_JSON)
        .when()
                .put("/api/reservations/{id}", id)
        .then()
                .spec(defaultError("/api/reservations/" + id));
    }

    @Test
    @DisplayName("RS-14 Changing a reservation that doesn't exist gives 404")
    void changingAnUnknownReservationGives404() {
        given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(newTable()))
        .when()
                .put("/api/reservations/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-15 Moving a reservation to a table that doesn't exist gives 404")
    void movingToAnUnknownTableGives404() {
        int id = newReservation(newTable());

        given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(UNKNOWN_ID))
        .when()
                .put("/api/reservations/{id}", id)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-16 A cancelled reservation can't be fetched and leaves the list")
    void aCancelledReservationIsGone() {
        int id = newReservation(newTable());

        given()
        .when()
                .delete("/api/reservations/{id}", id)
        .then()
                .statusCode(204)
                .body(emptyString());

        given()
        .when()
                .get("/api/reservations/{id}", id)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));

        given()
        .when()
                .get("/api/reservations")
        .then()
                .statusCode(200)
                .body("id", not(hasItem(id)));
    }

    @Test
    @DisplayName("RS-17 Cancelling a reservation twice gives 404 the second time")
    void cancellingTwiceGives404() {
        int id = newReservation(newTable());
        given().delete("/api/reservations/{id}", id).then().statusCode(204);

        given()
        .when()
                .delete("/api/reservations/{id}", id)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-17 Cancelling a reservation that doesn't exist gives 404")
    void cancellingAnUnknownReservationGives404() {
        given()
        .when()
                .delete("/api/reservations/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("RS-18 Cancelling with an unreadable ID gives 400")
    void cancellingAnUnreadableIdGives400() {
        given()
        .when()
                .delete("/api/reservations/{id}", UNREADABLE_ID)
        .then()
                .spec(defaultError("/api/reservations/" + UNREADABLE_ID));
    }

    // What the standard booking looks like once the new route has saved it.
    private static Map<String, Object> asBooked(int tableId) {
        return Map.of("tableId", tableId, "date", bookingDate(), "time", "19:00:00", "partySize", 2,
                "guestName", "Ama Mensah", "phone", "0244000111");
    }

    private static ResponseSpecification isReservation(int id, Map<String, Object> details) {
        ResponseSpecBuilder expected = new ResponseSpecBuilder()
                .expectStatusCode(200)
                .expectBody("id", equalTo(id));
        details.forEach((field, value) -> expected.expectBody(field, equalTo(value)));
        return expected.build();
    }
}
