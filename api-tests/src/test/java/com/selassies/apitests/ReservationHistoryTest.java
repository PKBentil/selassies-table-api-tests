package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.UNKNOWN_ID;
import static com.selassies.apitests.support.TestData.UNREADABLE_ID;
import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.newKey;
import static com.selassies.apitests.support.TestData.oldRouteBooking;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.nullValue;

@DisplayName("Reservation history")
class ReservationHistoryTest extends ApiTest {

    @Test
    @DisplayName("HS-01 The history shows every step in order, even after a cancellation")
    void theHistoryShowsEveryStepInOrder() {
        int tableId = newTable();
        String key = newKey();
        int id = reserve(tableId, key, booking()).then().statusCode(201).extract().path("id");
        given().contentType(ContentType.JSON).body(with(oldRouteBooking(tableId), "partySize", 3))
                .put("/api/reservations/{id}", id).then().statusCode(200);
        given().delete("/api/reservations/{id}", id).then().statusCode(204);

        given()
        .when()
                .get("/api/reservations/{id}/history", id)
        .then()
                .statusCode(200)
                .body("type", contains("CREATED", "UPDATED", "CANCELLED"))
                .body("source", contains("RESERVE_API", "LEGACY_API", "LEGACY_API"))
                .body("idempotencyKey", contains(equalTo(key), nullValue(), nullValue()))
                .body("reservation.id", everyItem(equalTo(id)))
                .body("reservation.partySize", contains(2, 3, 3))
                .body("reservation.status", contains("CONFIRMED", "CONFIRMED", "CANCELLED"));
    }

    @Test
    @DisplayName("HS-02 The history of a reservation that doesn't exist gives 404")
    void theHistoryOfAnUnknownReservationGives404() {
        given()
        .when()
                .get("/api/reservations/{id}/history", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "RESERVATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("HS-03 The history with an unreadable ID gives 400")
    void theHistoryWithAnUnreadableIdGives400() {
        given()
        .when()
                .get("/api/reservations/{id}/history", UNREADABLE_ID)
        .then()
                .spec(validationError("id"));
    }
}
