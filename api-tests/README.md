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
