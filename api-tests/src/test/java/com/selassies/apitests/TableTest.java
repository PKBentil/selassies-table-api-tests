package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.restassured.specification.ResponseSpecification;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.selassies.apitests.support.Errors.apiError;
import static com.selassies.apitests.support.Errors.defaultError;
import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.MALFORMED_JSON;
import static com.selassies.apitests.support.TestData.UNKNOWN_ID;
import static com.selassies.apitests.support.TestData.UNREADABLE_ID;
import static com.selassies.apitests.support.TestData.table;
import static com.selassies.apitests.support.TestData.with;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

@DisplayName("Tables")
class TableTest extends ApiTest {

    @Test
    @DisplayName("TB-01 The list of tables includes a new one")
    void theListIncludesANewTable() {
        int id = newTable();

        given()
        .when()
                .get("/api/tables")
        .then()
                .statusCode(200)
                .body("id", hasItem(id))
                .rootPath("find { it.id == " + id + " }")
                .body("label", equalTo("QA table"))
                .body("seats", equalTo(4))
                .body("area", equalTo("QA"));
    }

    @Test
    @DisplayName("TB-02 Fetching a table returns its details")
    void fetchingATableReturnsItsDetails() {
        int id = newTable();

        given()
        .when()
                .get("/api/tables/{id}", id)
        .then()
                .spec(isTable(id, table()));
    }

    @Test
    @DisplayName("TB-03 Fetching a table that doesn't exist gives 404")
    void fetchingAnUnknownTableGives404() {
        given()
        .when()
                .get("/api/tables/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("TB-03 Fetching a table with an unreadable ID gives 400")
    void fetchingAnUnreadableTableIdGives400() {
        given()
        .when()
                .get("/api/tables/{id}", UNREADABLE_ID)
        .then()
                .spec(defaultError("/api/tables/" + UNREADABLE_ID));
    }

    @Test
    @DisplayName("TB-04 Adding a table returns it, and Location leads to it")
    void addingATableReturnsItAndLocationLeadsToIt() {
        ValidatableResponse created = given()
                .contentType(ContentType.JSON)
                .body(table())
        .when()
                .post("/api/tables")
        .then()
                .statusCode(201)
                .body("label", equalTo("QA table"))
                .body("seats", equalTo(4))
                .body("area", equalTo("QA"));

        int id = created.extract().path("id");
        String location = created.header("Location", endsWith("/api/tables/" + id)).extract().header("Location");

        given()
        .when()
                .get(location)
        .then()
                .spec(isTable(id, table()));
    }

    @Test
    @DisplayName("TB-05 Adding a table with bad values names each one")
    void addingATableWithBadValuesNamesEachOne() {
        given()
                .contentType(ContentType.JSON)
                .body(Map.of("label", "", "seats", 0, "area", ""))
        .when()
                .post("/api/tables")
        .then()
                .spec(validationError("label", "seats", "area"));
    }

    @Test
    @DisplayName("TB-06 Adding a table with broken JSON is refused")
    void addingATableWithBrokenJsonIsRefused() {
        given()
                .contentType(ContentType.JSON)
                .body(MALFORMED_JSON)
        .when()
                .post("/api/tables")
        .then()
                .spec(defaultError("/api/tables"));
    }

    @Test
    @DisplayName("TB-07 Changing a table replaces every value, and the change is kept")
    void changingATableReplacesEveryValue() {
        int id = newTable();
        Map<String, Object> changed = Map.of("label", "Renamed", "seats", 6, "area", "Terrace");

        given()
                .contentType(ContentType.JSON)
                .body(changed)
        .when()
                .put("/api/tables/{id}", id)
        .then()
                .spec(isTable(id, changed));

        given()
        .when()
                .get("/api/tables/{id}", id)
        .then()
                .spec(isTable(id, changed));
    }

    @Test
    @DisplayName("TB-08 Changing a table to 0 seats is refused and changes nothing")
    void changingATableToNoSeatsIsRefused() {
        int id = newTable();

        given()
                .contentType(ContentType.JSON)
                .body(with(table(), "seats", 0))
        .when()
                .put("/api/tables/{id}", id)
        .then()
                .spec(validationError("seats"));

        given()
        .when()
                .get("/api/tables/{id}", id)
        .then()
                .spec(isTable(id, table()));
    }

    @Test
    @DisplayName("TB-08 Changing a table with broken JSON is refused")
    void changingATableWithBrokenJsonIsRefused() {
        int id = newTable();

        given()
                .contentType(ContentType.JSON)
                .body(MALFORMED_JSON)
        .when()
                .put("/api/tables/{id}", id)
        .then()
                .spec(defaultError("/api/tables/" + id));
    }

    @Test
    @DisplayName("TB-09 Changing a table that doesn't exist gives 404")
    void changingAnUnknownTableGives404() {
        given()
                .contentType(ContentType.JSON)
                .body(table())
        .when()
                .put("/api/tables/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("TB-10 A removed table can no longer be fetched")
    void aRemovedTableCanNoLongerBeFetched() {
        int id = newTable();

        given()
        .when()
                .delete("/api/tables/{id}", id)
        .then()
                .statusCode(204)
                .body(emptyString());

        given()
        .when()
                .get("/api/tables/{id}", id)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("TB-11 Removing a table that doesn't exist gives 404")
    void removingAnUnknownTableGives404() {
        given()
        .when()
                .delete("/api/tables/{id}", UNKNOWN_ID)
        .then()
                .spec(apiError(404, "TABLE_NOT_FOUND"));
    }

    @Test
    @DisplayName("TB-11 Removing a table with an unreadable ID gives 400")
    void removingAnUnreadableTableIdGives400() {
        given()
        .when()
                .delete("/api/tables/{id}", UNREADABLE_ID)
        .then()
                .spec(defaultError("/api/tables/" + UNREADABLE_ID));
    }

    // 200, with this ID and exactly the details that were sent.
    private static ResponseSpecification isTable(int id, Map<String, Object> details) {
        ResponseSpecBuilder expected = new ResponseSpecBuilder()
                .expectStatusCode(200)
                .expectBody("id", equalTo(id));
        details.forEach((field, value) -> expected.expectBody(field, equalTo(value)));
        return expected.build();
    }
}
