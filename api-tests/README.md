# API tests

[![API tests](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/api-tests.yml/badge.svg?branch=main)](https://github.com/PKBentil/selassies-table-api-tests/actions/workflows/api-tests.yml)

Automated tests for the Selassie's Table reservation API. They call the running API over HTTP, as the booking app does.
This is a separate Maven project, so the app's own build doesn't change.

[docs/TEST-NOTE.md](docs/TEST-NOTE.md) says what is and isn't covered, and [docs/RATIONALE.md](docs/RATIONALE.md) says why.
[sample-reports](sample-reports) has two finished reports to look at.

[docs/TEST-PLAN.md](docs/TEST-PLAN.md) says what is tested. Each test's name starts with its ID from the plan.

## On every push

GitHub Actions builds the API from the commit that was pushed and runs the whole suite against it, using the same Docker
command as below. A failed test fails the run. See [the workflow](../.github/workflows/api-tests.yml).

To read the report, open the run on the repository's **Actions** tab. The page says how many tests passed or failed, and
**test-report.html** is under Artifacts. It is saved whether the tests passed or not.

## Run them in Docker

This needs only Docker. From the repository's root folder:

```
docker compose -f api-tests/compose.yaml up --build --exit-code-from tests
```

It builds the API and the tests, waits until the API is ready, and runs one against the other. The command fails if any
test fails. The report is at `api-tests/results/allure-report/index.html`.

The first build downloads everything, which can take ten minutes or more. After that, a run takes about two minutes. To
remove the containers afterwards:

```
docker compose -f api-tests/compose.yaml down
```

## Run them without Docker

You need Java 21 or later, and Maven.

1. In the repository's root folder, start the API and leave it running:

   ```
   mvn spring-boot:run
   ```

2. In a second terminal, in this folder, run the tests:

   ```
   mvn clean verify
   ```

The first run also downloads the report tool, which can take a few minutes. After that, a run takes about two minutes.

The tests call `http://localhost:8080`. To use another address, set the `API_BASE_URL` environment variable.
The two rush tests repeat 40 times. To change that, here or in Docker, set `RACE_ROUNDS`.

## Would the tests notice a broken API?

A suite that passes only shows that it found nothing. To show that it *would* find a double booking, we break copies of the
API on purpose and check that the right tests fail. The real code never changes.

| What we break | Tests that must fail |
|---|---|
| The check that a table is already taken | CF-01 |
| Remembering requests that were already handled | RT-01 |
| The locks that stop requests from overlapping | CF-02 and RT-02 |
| The name of a field in the contract | TB-02 |

GitHub does this on every push, in a separate workflow called **Broken copies**. To do it yourself, with Docker running, use
this command in Git Bash or on Linux or a Mac:

```
bash api-tests/broken-copies/check.sh
```

It takes about four minutes. Each `.patch` file in `broken-copies/` is one breakage, and says at the top what it breaks and
which tests must notice. To add one, add a file. If the API's code changes and a patch no longer fits, the check says so.

## Read the report

Every run makes an Allure report, passed or failed: `target/allure-report/index.html`, or `results/allure-report/index.html`
if you used Docker. Open it with a double click. That one file is the whole report, so you can also send it to
someone.

Failed tests are marked in red. Open one to see what was expected, what came back, and every request the test sent.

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
