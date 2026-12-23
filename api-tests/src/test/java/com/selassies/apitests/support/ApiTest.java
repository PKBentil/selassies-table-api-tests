package com.selassies.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.RestAssured;
import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeAll;

import java.net.ConnectException;
import java.util.List;
import java.util.Map;

// What every API test starts from: where the API is, and a request whose response is checked against
// the contract and recorded in the report.
public abstract class ApiTest {

    private static final String BASE_URL =
            System.getenv().getOrDefault("API_BASE_URL", "http://localhost:8080");

    private static final RequestSpecification API = new RequestSpecBuilder()
            .setBaseUri(BASE_URL)
            .setAccept(ContentType.JSON)
            // The contract check goes first, so that a response it rejects is still in the report.
            .addFilter(new ContractFilter())
            .addFilter(new AllureRestAssured())
            .build();

    // Checked against the contract, but left out of the report: for tests that send hundreds of requests.
    private static final RequestSpecification UNREPORTED_API = new RequestSpecBuilder()
            .setBaseUri(BASE_URL)
            .setAccept(ContentType.JSON)
            .addFilter(new ContractFilter())
            .build();

    // Without this, a forgotten API shows up as a connection error in every single test.
    @BeforeAll
    static void apiIsRunning() throws Exception {
        try {
            RestAssured.given().baseUri(BASE_URL).get("/api/tables");
        } catch (Exception e) {
            // REST Assured passes on the ConnectException without declaring it, so it can't be caught by name.
            if (!(e instanceof ConnectException)) {
                throw e;
            }
            throw new IllegalStateException("No API answered at " + BASE_URL
                    + ". Start it first, or set API_BASE_URL to where it is running.", e);
        }
    }

    protected static RequestSpecification given() { return RestAssured.given().spec(API); }

    // Every test makes its own table, so tests never get in each other's way.
    protected static int newTable() { return newTable(4); }

    protected static int newTable(int seats) {
        return given().contentType(ContentType.JSON).body(TestData.with(TestData.table(), "seats", seats))
                .post("/api/tables")
                .then().statusCode(201).extract().path("id");
    }

    // Sends a booking to the new route. The test decides what the answer should be.
    protected static Response reserve(int tableId, String key, Map<String, Object> booking) {
        return reserve(given(), tableId, key, booking);
    }

    protected static Response reserveUnreported(int tableId, String key, Map<String, Object> booking) {
        return reserve(RestAssured.given().spec(UNREPORTED_API), tableId, key, booking);
    }

    private static Response reserve(RequestSpecification request, int tableId, String key,
                                    Map<String, Object> booking) {
        return request.contentType(ContentType.JSON).header("Idempotency-Key", key).body(booking)
                .post("/api/tables/{tableId}/reservations", tableId);
    }

    // For tests that need a reservation to exist but aren't about making one.
    protected static int newReservation(int tableId) {
        return reserve(tableId, TestData.newKey(), TestData.booking())
                .then().statusCode(201).extract().path("id");
    }

    // Every live reservation for this table on the standard date: the proof of what was really booked.
    protected static List<Map<String, Object>> bookingsFor(int tableId) {
        return given().queryParam("date", TestData.bookingDate()).get("/api/reservations")
                .then().statusCode(200).extract().path("findAll { it.tableId == " + tableId + " }");
    }
}
