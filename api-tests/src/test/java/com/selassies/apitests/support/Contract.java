package com.selassies.apitests.support;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// The API's contract, docs/openapi.yaml, and whether a response keeps to it.
// Fields the contract doesn't mention are allowed, so new ones never fail a test.
public class Contract {

    private static final String JSON = "application/json";

    private final JsonNode document;
    private final SchemaRegistry schemas = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    private final Map<String, Schema> compiled = new ConcurrentHashMap<>();

    private Contract(JsonNode document) {
        this.document = document;
        requireEveryListedField();
    }

    public static Contract load() {
        try (InputStream file = Contract.class.getResourceAsStream("/openapi.yaml")) {
            if (file == null) {
                throw new IllegalStateException("docs/openapi.yaml was not found next to the api-tests folder");
            }
            return new Contract(new YAMLMapper().readTree(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // Everything wrong with a response, or an empty list when it is what the contract promises.
    public List<String> problemsWith(String method, String path, int status, String contentType, String body) {
        String route = routeFor(method, path);
        if (route == null) {
            return List.of("the contract has no such route");
        }
        JsonNode response = document.path("paths").path(route).path(method.toLowerCase(Locale.ROOT))
                .path("responses").path(String.valueOf(status));
        if (response.isMissingNode()) {
            return List.of("the contract doesn't list status " + status + " for this route");
        }
        JsonNode content = response.path("content");
        if (content.isMissingNode()) {
            return body.isEmpty() ? List.of() : List.of("the contract says there is no body");
        }
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith(JSON)) {
            return List.of("Content-Type is " + contentType + ", not " + JSON);
        }
        Schema schema = compiled.computeIfAbsent(method + " " + route + " " + status,
                id -> compile(id, content.path(JSON).path("schema")));
        List<String> problems = new ArrayList<>();
        // Without this setting, formats such as date and uuid are not checked.
        schema.validate(body, InputFormat.JSON, context -> context.executionConfig(
                        config -> config.formatAssertionsEnabled(true)))
                .forEach(error -> problems.add(error.toString()));
        return problems;
    }

    // The contract marks no response field as required, so by itself it would accept an empty {}.
    // The API always sends every field it lists, so here they all count as required.
    private void requireEveryListedField() {
        for (JsonNode schema : document.path("components").path("schemas")) {
            JsonNode properties = schema.path("properties");
            if (schema instanceof ObjectNode object && !properties.isMissingNode()) {
                ArrayNode required = object.putArray("required");
                properties.propertyNames().forEach(required::add);
            }
        }
    }

    // /api/tables/availability also fits /api/tables/{id}, so the route with the fewest placeholders wins.
    private String routeFor(String method, String path) {
        return document.path("paths").propertyNames().stream()
                .filter(route -> path.matches(route.replaceAll("\\{[^/]+}", "[^/]+")))
                .filter(route -> document.path("paths").path(route).has(method.toLowerCase(Locale.ROOT)))
                .min(Comparator.comparingLong(route -> route.chars().filter(c -> c == '{').count()))
                .orElse(null);
    }

    // The shared schemas go in alongside, so that "#/components/schemas/..." can be found.
    private Schema compile(String id, JsonNode schema) {
        ObjectNode whole = ((ObjectNode) schema).deepCopy();
        whole.set("components", document.path("components"));
        return schemas.getSchema(SchemaLocation.of("contract:" + id.replaceAll("[^A-Za-z0-9]", "-")), whole);
    }
}
