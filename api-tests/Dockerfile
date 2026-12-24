# The API test suite. Build it from the repository's root folder, because it needs the contract in docs/:
#   docker build -f api-tests/Dockerfile -t selassies-api-tests .
FROM maven:3.9.16-eclipse-temurin-21

# The report tool runs on Node.js, which needs this library
RUN apt-get update && apt-get install -y --no-install-recommends libatomic1 && rm -rf /var/lib/apt/lists/*

WORKDIR /work

# Downloads everything first, by running the one test class that needs no API. Only these few files are
# copied before it, so that changing a test doesn't download it all again. After this step the suite
# needs no internet, and the build has already proved that the image works.
COPY docs/openapi.yaml docs/
COPY api-tests/pom.xml api-tests/allurerc.yml api-tests/
COPY api-tests/src/test/resources api-tests/src/test/resources
COPY api-tests/src/test/java/com/selassies/apitests/support/Contract.java api-tests/src/test/java/com/selassies/apitests/support/
COPY api-tests/src/test/java/com/selassies/apitests/ContractTest.java api-tests/src/test/java/com/selassies/apitests/
RUN mvn -B -q -f api-tests/pom.xml clean verify -Dit.test=ContractTest \
    && test -f api-tests/target/allure-report/index.html \
    && rm -r api-tests/target

COPY api-tests/src api-tests/src

# Runs everything, copies the results to /results whether or not the tests passed, and then ends with
# the tests' own exit code, so that a failure is never hidden. Old results are removed first: if the run
# can't even start, there must be no earlier report to mistake for a new one. Allure's files are private
# to this container's user, so they are opened up for whoever collects them, such as GitHub Actions.
CMD ["sh", "-c", "mkdir -p /results && rm -rf /results/*; mvn -B -o -f api-tests/pom.xml clean verify; code=$?; cp -r api-tests/target/allure-report api-tests/target/allure-results api-tests/target/failsafe-reports /results/; chmod -R a+rX /results; exit $code"]
