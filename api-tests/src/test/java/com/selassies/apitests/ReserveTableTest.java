package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.selassies.apitests.support.TestData.booking;
import static com.selassies.apitests.support.TestData.bookingDate;
import static com.selassies.apitests.support.TestData.newKey;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

@DisplayName("Reserve a table")
class ReserveTableTest extends ApiTest {

    @Test
    @DisplayName("RV-01 Reserving a free table confirms it, and Location leads to it")
    void reservingAFreeTableConfirmsIt() {
        int tableId = newTable();

        ValidatableResponse reserved = given()
                .contentType(ContentType.JSON)
                .header("Idempotency-Key", newKey())
                .body(booking())
        .when()
                .post("/api/tables/{tableId}/reservations", tableId)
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
}
