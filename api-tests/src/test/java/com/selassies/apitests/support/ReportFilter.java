package com.selassies.apitests.support;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

import java.net.URI;

// Records each request and its answer in the report, named so that a reader can follow the test:
// "POST /api/tables/5/reservations" instead of "HTTP exchange" every time.
class ReportFilter implements Filter {

    @Override
    public Response filter(FilterableRequestSpecification request, FilterableResponseSpecification expected,
                           FilterContext context) {
        String name = request.getMethod() + " " + URI.create(request.getURI()).getPath();
        return new AllureRestAssured().setAttachmentName(name).filter(request, expected, context);
    }
}
