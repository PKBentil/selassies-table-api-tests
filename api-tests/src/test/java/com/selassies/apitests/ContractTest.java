package com.selassies.apitests;

import com.selassies.apitests.support.Contract;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;

// Tests the check that every other test relies on. These need no API.
@DisplayName("The contract check")
class ContractTest {

    private static final Contract CONTRACT = Contract.load();
    private static final String GOOD_TABLE = """
            {"id": 5, "label": "QA table", "seats": 4, "area": "QA"}""";

    @Test
    @DisplayName("Accepts a response that keeps to the contract")
    void acceptsAGoodResponse() {
        assertThat(check(200, GOOD_TABLE), empty());
    }

    @Test
    @DisplayName("Accepts a new field, such as one the waitlist may add")
    void acceptsANewField() {
        assertThat(check(200, GOOD_TABLE.replace("}", ", \"waitlistLength\": 2}")), empty());
    }

    @Test
    @DisplayName("Catches a missing field")
    void catchesAMissingField() {
        assertThat(check(200, GOOD_TABLE.replace("\"seats\": 4, ", "")), contains(containsString("seats")));
    }

    @Test
    @DisplayName("Catches a value of the wrong type")
    void catchesAWrongType() {
        assertThat(check(200, GOOD_TABLE.replace("4", "\"four\"")), contains(containsString("seats")));
    }

    @Test
    @DisplayName("Catches a badly written date")
    void catchesABadDate() {
        String reservations = """
                [{"id": 1, "tableId": 5, "date": "soon", "time": "19:00:00", "partySize": 2,
                  "guestName": "Ama", "phone": "0244000111"}]""";
        assertThat(CONTRACT.problemsWith("GET", "/api/reservations", 200, "application/json", reservations),
                contains(containsString("date")));
    }

    @Test
    @DisplayName("Catches a status the contract doesn't list")
    void catchesAnUnlistedStatus() {
        assertThat(check(500, "{}"), contains(containsString("500")));
    }

    @Test
    @DisplayName("Catches a body where there should be none")
    void catchesAnUnexpectedBody() {
        assertThat(CONTRACT.problemsWith("DELETE", "/api/tables/5", 204, null, "gone"),
                contains(containsString("no body")));
    }

    @Test
    @DisplayName("Catches a body that isn't JSON")
    void catchesTheWrongContentType() {
        assertThat(CONTRACT.problemsWith("GET", "/api/tables/5", 200, "text/html", "<html>"),
                contains(containsString("text/html")));
    }

    private static List<String> check(int status, String body) {
        return CONTRACT.problemsWith("GET", "/api/tables/5", status, "application/json", body);
    }
}
