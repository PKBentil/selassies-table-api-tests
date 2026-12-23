package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.selassies.apitests.support.Errors.defaultError;
import static com.selassies.apitests.support.Errors.validationError;
import static com.selassies.apitests.support.TestData.MALFORMED_JSON;
import static com.selassies.apitests.support.TestData.table;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;

@DisplayName("Tables")
class TableTest extends ApiTest {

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
                .statusCode(200)
                .body("id", equalTo(id))
                .body("label", equalTo("QA table"))
                .body("seats", equalTo(4))
                .body("area", equalTo("QA"));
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
}
