package com.selassies.apitests.support;

import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.net.URI;
import java.util.List;

// Checks every response against the contract, so no test can forget to.
class ContractFilter implements Filter {

    private final Contract contract = Contract.load();

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification expected,
                           FilterContext context) {
        Response response = context.next(request, expected);
        String path = URI.create(request.getURI()).getPath();
        String body = response.asString();
        List<String> problems = contract.problemsWith(request.getMethod(), path, response.statusCode(),
                response.contentType(), body);
        if (!problems.isEmpty()) {
            throw new AssertionError("%s %s answered %d, which breaks the contract:%n- %s%nThe body was: %s"
                    .formatted(request.getMethod(), path, response.statusCode(),
                            String.join(System.lineSeparator() + "- ", problems), body));
        }
        return response;
    }
}
