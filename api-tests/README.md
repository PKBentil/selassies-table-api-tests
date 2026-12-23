# API tests

Automated tests for the Selassie's Table reservation API. They call the running API over HTTP, as the booking app does.
This is a separate Maven project, so the app's own build doesn't change.

[docs/TEST-PLAN.md](docs/TEST-PLAN.md) says what is tested. Each test's name starts with its ID from the plan.

## Run them

You need Java 21 or later, and Maven.

1. In the repository's root folder, start the API and leave it running:

   ```
   mvn spring-boot:run
   ```

2. In a second terminal, in this folder, run the tests:

   ```
   mvn clean test
   ```

The tests call `http://localhost:8080`. To use another address, set the `API_BASE_URL` environment variable.

## Explore the API in Postman

[postman/selassies-table.postman_collection.json](postman/selassies-table.postman_collection.json) has every endpoint,
with checks on each answer. It needs no other setup.

1. Start the API as above.
2. In Postman, choose **Import** and pick that file.
3. Run the whole collection, or send requests one at a time. Start with **TB-04 Add a table**, and go through the folders
   in order: later requests use the table and reservation that earlier ones made.

To use another address, change the collection's `baseUrl` variable. You can also run it without Postman, if you have
Node.js. From the repository's root folder:

```
npx newman@6.2.3 run api-tests/postman/selassies-table.postman_collection.json
```

It's for exploring and quick checks. The automated suite is the Java one.
