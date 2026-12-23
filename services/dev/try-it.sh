#!/usr/bin/env bash
# Full check of M2 and M5.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
courses=${COURSE_URL:-http://localhost:8082}/api/v1
reviews=${REVIEW_URL:-http://localhost:8085}/api/v1
trainer=$("$here/token.sh" TRAINER 10 "Tina Trainer")
learner=$("$here/token.sh" LEARNER 20 "Leo Learner")
admin=$("$here/token.sh" ADMIN 1 "Ada Admin")
enrollment=$(date +%s)

# call STATUS TOKEN METHOD URL [JSON]
call() {
  local out
  out=$(curl -sS -w '\n%{http_code}' -X "$3" -H "Authorization: Bearer $2" -H 'Content-Type: application/json' ${5:+-d "$5"} "$4")
  body=${out%$'\n'*}
  [ "${out##*$'\n'}" = "$1" ] || { echo "FAILED: $3 $4 gave ${out##*$'\n'}, expected $1"; echo "$body"; exit 1; }
}
# wait_for TEXT STATUS TOKEN METHOD URL [JSON]
wait_for() {
  local text=$1; shift
  for _ in $(seq 30); do call "$@"; grep -qF "$text" <<<"$body" && return; sleep 1; done
  echo "FAILED: never saw $text"; echo "$body"; exit 1
}

call 201 "$trainer" POST "$courses/courses" '{"title":"Java Basics","description":"Start here","category":"Programming"}'
course=$(sed -E 's/.*"courseId":([0-9]+).*/\1/' <<<"$body");         echo "ok  trainer created course $course"
call 403 "$learner" GET "$courses/courses/$course";                  echo "ok  learner can't see the draft"
call 403 "$learner" PATCH "$courses/courses/$course/publish";        echo "ok  learner can't publish it"
call 200 "$trainer" PATCH "$courses/courses/$course/publish";        echo "ok  trainer published it"
call 403 "$learner" POST "$reviews/enrollments/$enrollment/reviews" '{"rating":5}'
echo "ok  learner can't review a course they haven't finished"

"$here/pretend-m4.sh" completed "$enrollment" 20 "$course" >/dev/null
wait_for '"enrollmentStatus":"COMPLETED"' 200 "$learner" GET "$courses/courses/$course"
echo "ok  course service heard from M4 that the learner finished"
for _ in $(seq 30); do
  code=$(curl -s -o /tmp/lms-review.json -w '%{http_code}' -X POST -H "Authorization: Bearer $learner" -H 'Content-Type: application/json' \
    -d '{"rating":4,"comment":"Clear and useful"}' "$reviews/enrollments/$enrollment/reviews")
  [ "$code" = 403 ] || break
  sleep 1
done
[ "$code" = 201 ] || { echo "FAILED: writing the review gave $code"; cat /tmp/lms-review.json; exit 1; }
body=$(cat /tmp/lms-review.json); review=$(sed -E 's/.*"reviewId":([0-9]+).*/\1/' <<<"$body")
echo "ok  learner wrote review $review"
call 200 "$admin" PATCH "$reviews/admin/reviews/$review/moderation" '{"decision":"APPROVED"}'; echo "ok  admin approved it"
wait_for '"averageRating":4.0' 200 "$learner" GET "$courses/courses/$course"
echo "ok  the 4-star rating reached the course page through Kafka"
call 200 "$trainer" PATCH "$courses/courses/$course/archive";        echo "ok  trainer archived the course"
call 200 "$trainer" PATCH "$courses/courses/$course/publish";        echo "ok  trainer published it again"
echo "Everything works."
