#!/usr/bin/env bash
# Tests the tests. For each .patch file here, it breaks a COPY of the API in that one way, runs the whole
# suite against the copy, and checks that the tests named in the file fail. The real code never changes.
#
#   bash api-tests/broken-copies/check.sh              all of them
#   bash api-tests/broken-copies/check.sh 1 3          only those numbers
set -uo pipefail
cd "$(dirname "$0")/../.." || exit 1

results=api-tests/results/broken-copies
summary="${GITHUB_STEP_SUMMARY:-/dev/null}"
compose=(docker compose -p selassies-broken-copies -f api-tests/compose.yaml -f api-tests/broken-copies/compose.yaml)
copy=$(mktemp -d) || exit 1
trap '"${compose[@]}" down >/dev/null 2>&1; docker rmi -f selassies-broken-api >/dev/null 2>&1; rm -rf "$copy"' EXIT

stop() { echo "ERROR: $1"; echo "**$1**" >> "$summary"; exit 1; }

"${compose[@]}" build -q tests || stop "The test image could not be built."
printf '## Would the tests notice a broken API?\n\n| What we broke | Test that must notice | Noticed? |\n|---|---|---|\n' >> "$summary"

missed=0
patches=()
if [ $# -eq 0 ]; then patches=(api-tests/broken-copies/*.patch); fi
for number in "$@"; do patches+=(api-tests/broken-copies/"$number"-*.patch); done

for patch in "${patches[@]}"; do
  [ -f "$patch" ] || stop "There is no such broken copy: $patch"
  name=$(basename "$patch" .patch)
  echo; echo "== $name: $(head -1 "$patch")"

  rm -rf "${copy:?}"/* && cp -R pom.xml src "$copy"
  # Windows checkouts have different line endings, which the patch would not match.
  find "$copy/src" -name '*.java' -exec sed -i 's/\r$//' {} +
  (cd "$copy" && tr -d '\r' < "$OLDPWD/$patch" | git apply -) \
    || stop "$name no longer fits the API's code. Update that file."
  docker build -q -f api-tests/api.Dockerfile -t selassies-broken-api "$copy" >/dev/null \
    || stop "The API could not be built with $name."

  "${compose[@]}" up --no-build --force-recreate --exit-code-from tests > "$copy/run.log" 2>&1
  outcome=$?
  ls "$results"/failsafe-reports/*.txt >/dev/null 2>&1 || { tail -30 "$copy/run.log"; stop "The tests could not run against $name."; }
  echo "   $(cat "$results"/failsafe-reports/*.txt | grep -c '<<< FAILURE!$') tests failed"

  while read -r id test; do
    # It counts only if that test failed an assertion, and the whole run failed because of it.
    if [ "$outcome" -ne 0 ] && grep -qF ".$test -- " <(grep -h '<<< FAILURE!' "$results"/failsafe-reports/*.txt); then
      answer="yes"
    else
      answer="NO"; missed=$((missed + 1))
    fi
    echo "   $id noticed: $answer"
    echo "| $(head -1 "$patch") | $id | $answer |" >> "$summary"
  done < <(tr -d '\r' < "$patch" | sed -n 's/^Must fail: //p')
  "${compose[@]}" down >/dev/null 2>&1
done

echo
[ "$missed" -eq 0 ] || stop "The test suite has a gap. Problems it did not notice: $missed."
echo "Every broken copy was noticed."
