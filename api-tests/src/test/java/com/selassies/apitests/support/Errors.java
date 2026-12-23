package com.selassies.apitests.support;

import io.restassured.builder.ResponseSpecBuilder;
import io.restassured.parsing.Parser;
import io.restassured.specification.ResponseSpecification;

import static org.hamcrest.Matchers.aMapWithSize;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;

// What each kind of refusal must look like. The wording of messages is left alone: it is for people,
// and may change.
public final class Errors {

    private Errors() { }

    // A refusal with a code. fields: exactly the inputs it must name, if any.
    public static ResponseSpecification apiError(int status, String code, String... fields) {
        ResponseSpecBuilder expected = refusal(status)
                .expectBody("status", equalTo(status))
                .expectBody("code", equalTo(code))
                .expectBody("fields", aMapWithSize(fields.length));
        for (String field : fields) {
            expected.expectBody("fields", hasKey(field));
        }
        return expected.build();
    }

    public static ResponseSpecification validationError(String... fields) {
        return apiError(400, "VALIDATION_FAILED", fields);
    }

    // The original routes answer this way when they can't read a value at all.
    public static ResponseSpecification defaultError(String path) {
        return refusal(400)
                .expectBody("status", equalTo(400))
                .expectBody("path", equalTo(path))
                .build();
    }

    // Without a default parser, an answer with no body, such as a 204, is reported as a missing
    // content type and the real problem, the wrong status, is never mentioned.
    private static ResponseSpecBuilder refusal(int status) {
        return new ResponseSpecBuilder().setDefaultParser(Parser.JSON).expectStatusCode(status);
    }
}
