package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.bookingDate;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.oldRouteBooking;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

// Double bookings that the contract still allows on the original routes. These tests record them so
// that nobody is surprised. If one fails because the API now refuses, that is an improvement:
// update the contract and the test together.
@DisplayName("Known risks")
class KnownRiskTest extends ApiTest {

    @Test
    @DisplayName("KR-01 The old create route accepts a table that is already taken")
    void theOldCreateRouteDoubleBooks() {
        int tableId = newTable();
        newReservation(tableId);

        given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(tableId))
        .when()
                .post("/api/reservations")
        .then()
                .statusCode(201);

        assertTwoBookingsAtSeven(tableId);
    }

    @Test
    @DisplayName("KR-02 Changing a reservation can move it onto a taken slot")
    void changingAReservationCanDoubleBook() {
        int tableId = newTable();
        newReservation(tableId);
        int later = reserve(tableId, newKey(), with(booking(), "time", "21:00"))
                .then().statusCode(201).extract().path("id");

        given()
                .contentType(ContentType.JSON)
                .body(oldRouteBooking(tableId))
        .when()
                .put("/api/reservations/{id}", later)
        .then()
                .statusCode(200)
                .body("time", equalTo("19:00:00"));

        assertTwoBookingsAtSeven(tableId);
    }

    private static void assertTwoBookingsAtSeven(int tableId) {
        given()
                .queryParam("date", bookingDate())
        .when()
                .get("/api/reservations")
        .then()
                .statusCode(200)
                .body("findAll { it.tableId == " + tableId + " && it.time == '19:00:00' }", hasSize(2));
    }
}
