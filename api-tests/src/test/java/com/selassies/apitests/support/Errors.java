package com.selassies.apitests.support;

import io.restassured.builder.ResponseSpecBuilder;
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
        ResponseSpecBuilder expected = new ResponseSpecBuilder()
                .expectStatusCode(status)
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
        return new ResponseSpecBuilder()
                .expectStatusCode(400)
                .expectBody("status", equalTo(400))
                .expectBody("path", equalTo(path))
                .build();
    }
}
