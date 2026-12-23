#!/usr/bin/env bash
set -u
GATEWAY="${GATEWAY:-http://localhost:8080}"
ADMIN_EMAIL="${ADMIN_EMAIL:?set ADMIN_EMAIL}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:?set ADMIN_PASSWORD}"
RUN="$(date +%s)"
failures=0

expect() {
  local want="$1" name="$2"; shift 2
  local got
  got="$(curl -s -o /tmp/smoke_body -w '%{http_code}' "$@")"
  if [ "$got" = "$want" ]; then
    echo "PASS $got $name"
  else
    echo "FAIL $got (wanted $want) $name: $(head -c 200 /tmp/smoke_body)"
    failures=$((failures + 1))
  fi
}

json() { python3 -c "import json,sys; print(json.load(open('/tmp/smoke_body'))$1)"; }

login() {
  curl -s -X POST "$GATEWAY/api/v1/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}" | python3 -c "import json,sys; print(json.load(sys.stdin)['accessToken'])"
}

expect 200 "gateway health" "$GATEWAY/actuator/health"
for service in identity catalog content enrollment review notification; do
  expect 200 "$service API docs" "$GATEWAY/docs/$service"
done

ADMIN="$(login "$ADMIN_EMAIL" "$ADMIN_PASSWORD")"
expect 201 "admin creates a trainer" -X POST "$GATEWAY/api/v1/auth/register" -H "Authorization: Bearer $ADMIN" \
  -H 'Content-Type: application/json' \
  -d "{\"email\":\"trainer$RUN@lms.test\",\"password\":\"Password123\",\"fullName\":\"Smoke Trainer\",\"requestedRole\":\"TRAINER\"}"
expect 201 "learner registers" -X POST "$GATEWAY/api/v1/auth/register" -H 'Content-Type: application/json' \
  -d "{\"email\":\"learner$RUN@lms.test\",\"password\":\"Password123\",\"fullName\":\"Smoke Learner\"}"
TRAINER="$(login "trainer$RUN@lms.test" Password123)"
LEARNER="$(login "learner$RUN@lms.test" Password123)"

expect 401 "no token is 401" "$GATEWAY/api/v1/users/me"
expect 403 "learner on admin route is 403" -H "Authorization: Bearer $LEARNER" "$GATEWAY/api/v1/admin/users"
expect 200 "own profile" -H "Authorization: Bearer $LEARNER" "$GATEWAY/api/v1/users/me"
LEARNER_ID="$(json "['userId']")"
expect 200 "admin gives the learner a second role" -X PATCH "$GATEWAY/api/v1/admin/users/$LEARNER_ID/roles" \
  -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' -d '{"role":"TRAINER"}'
expect 200 "admin removes that role again" -X DELETE "$GATEWAY/api/v1/admin/users/$LEARNER_ID/roles/TRAINER" -H "Authorization: Bearer $ADMIN"
expect 400 "the last role can't be removed" -X DELETE "$GATEWAY/api/v1/admin/users/$LEARNER_ID/roles/LEARNER" -H "Authorization: Bearer $ADMIN"

expect 201 "trainer creates a course" -X POST "$GATEWAY/api/v1/courses" -H "Authorization: Bearer $TRAINER" \
  -H 'Content-Type: application/json' -d "{\"title\":\"Smoke $RUN\",\"description\":\"Smoke test\",\"category\":\"Testing\"}"
COURSE="$(json "['courseId']")"
for attempt in 1 2 3 4 5 6 7 8 9 10; do
  code="$(curl -s -o /tmp/smoke_body -w '%{http_code}' -X POST "$GATEWAY/api/v1/courses/$COURSE/modules" \
    -H "Authorization: Bearer $TRAINER" -H 'Content-Type: application/json' -d '{"title":"Basics"}')"
  [ "$code" = 201 ] && break
  sleep 1
done
expect 201 "content knows the new course" -X POST "$GATEWAY/api/v1/courses/$COURSE/modules" \
  -H "Authorization: Bearer $TRAINER" -H 'Content-Type: application/json' -d '{"title":"More"}'
MODULE="$(json "['id']")"
expect 201 "trainer adds a lesson" -X POST "$GATEWAY/api/v1/modules/$MODULE/lessons" -H "Authorization: Bearer $TRAINER" \
  -H 'Content-Type: application/json' -d '{"title":"Intro","type":"TEXT","contentText":"Hello","required":true}'
expect 200 "trainer publishes" -X PATCH "$GATEWAY/api/v1/courses/$COURSE/publish" -H "Authorization: Bearer $TRAINER"
expect 200 "visitors see the catalogue" "$GATEWAY/api/v1/courses?q=Smoke%20$RUN"
expect 202 "learner enrols" -X POST "$GATEWAY/api/v1/courses/$COURSE/enrollments" -H "Authorization: Bearer $LEARNER"
expect 200 "learner's enrolments" -H "Authorization: Bearer $LEARNER" "$GATEWAY/api/v1/enrollments"
expect 200 "rating summary" "$GATEWAY/api/v1/courses/$COURSE/rating-summary"
expect 200 "notifications" -H "Authorization: Bearer $LEARNER" "$GATEWAY/api/v1/notifications"
expect 200 "admin dashboard" -H "Authorization: Bearer $ADMIN" "$GATEWAY/api/v1/admin/reports/summary"

echo
[ "$failures" -eq 0 ] && echo "All smoke checks passed" || echo "$failures smoke checks failed"
exit "$failures"
