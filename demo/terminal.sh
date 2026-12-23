# Sets up a terminal for calling the API by hand. Load it, don't run it:
#   source demo/terminal.sh        (from the repo root, with the stack running; needs jq)
# Makes a new trainer, learner and published course each time, and sets GW, KAFKA, TRAINER, LEARNER and COURSE.
set -a; source infrastructure/docker/.env; set +a
GW=${GATEWAY:-http://localhost:8080}; KAFKA=lms-kafka; RUN=$(date +%H%M%S)
# The gateway allows 20 sign-ups and logins a minute. auth waits and retries when that is used up.
auth() {
  local out code n
  for n in {1..16}; do
    out=$(curl -s -w '\n%{http_code}' -X POST "$GW/api/v1/auth/$1" -H 'Content-Type: application/json' ${3:+-H} ${3:+"Authorization: Bearer $3"} -d "$2")
    code=${out##*$'\n'}
    if [ "$code" != 429 ]; then
      case $code in 2*) ;; *) echo "PROBLEM: $1 gave $code" >&2 ;; esac
      printf '%s\n' "${out%$'\n'*}"; return
    fi
    [ "$n" = 1 ] && echo "Login limit reached, waiting up to a minute..." >&2
    sleep 5
  done
  echo "PROBLEM: still over the login limit" >&2
}
login() { auth login "{\"email\":\"$1\",\"password\":\"$2\"}" | jq -r .accessToken; }
ADMIN=$(login "$ADMIN_EMAIL" "$ADMIN_PASSWORD")
auth register "{\"email\":\"tina$RUN@lms.test\",\"password\":\"Password123\",\"fullName\":\"Tina Trainer\",\"requestedRole\":\"TRAINER\"}" "$ADMIN" | jq -c '{email, roles}'
auth register "{\"email\":\"leo$RUN@lms.test\",\"password\":\"Password123\",\"fullName\":\"Leo Learner\"}" | jq -c '{email, roles}'
TRAINER=$(login "tina$RUN@lms.test" Password123); LEARNER=$(login "leo$RUN@lms.test" Password123)
COURSE=$(curl -s -X POST $GW/api/catalog/courses -H "Authorization: Bearer $TRAINER" -H 'Content-Type: application/json' -d "{\"title\":\"Intro to Microservices $RUN\",\"description\":\"Demo course\",\"category\":\"Programming\"}" | jq .courseId)
curl -s -X PATCH $GW/api/catalog/courses/$COURSE/publish -H "Authorization: Bearer $TRAINER" | jq -c '{courseId, status}'
case "$COURSE" in ''|null) echo "NOT ready: something above failed. Run this again." ;; *)
  if [ ${#TRAINER} -gt 20 ] && [ ${#LEARNER} -gt 20 ]; then echo "Ready: course $COURSE. Logins last 15 minutes. Start at beat 1."; else echo "NOT ready: a login failed. Run this again."; fi ;; esac
