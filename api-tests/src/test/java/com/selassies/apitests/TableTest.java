package com.selassies.apitests;

import com.selassies.apitests.support.ApiTest;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;

@DisplayName("Tables")
class TableTest extends ApiTest {

    @Test
    @DisplayName("TB-04 Adding a table returns it, and Location leads to it")
    void addingATableReturnsItAndLocationLeadsToIt() {
        Map<String, Object> table = Map.of("label", "QA table", "seats", 4, "area", "QA");

        ValidatableResponse created = given()
                .contentType(ContentType.JSON)
                .body(table)
        .when()
                .post("/api/tables")
        .then()
                .statusCode(201)
                .contentType(ContentType.JSON)
                .body("id", greaterThan(0))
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
                .contentType(ContentType.JSON)
                .body("id", equalTo(id))
                .body("label", equalTo("QA table"))
                .body("seats", equalTo(4))
                .body("area", equalTo("QA"));
    }
}
