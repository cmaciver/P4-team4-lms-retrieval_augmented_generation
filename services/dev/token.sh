#!/usr/bin/env bash
# Prints a dev login token.
#   token.sh TRAINER 10 "Tina Trainer"
# userId is a UUID or number
# Uses LMS_JWT_SECRET or JWT_SECRET if set.
set -euo pipefail

# short numbers become 00000000-0000-0000-0000-<hex>
user_id() { case $1 in *-*) echo "$1" ;; *) printf '00000000-0000-0000-0000-%012x' "$1" ;; esac; }

role=${1:?usage: token.sh ADMIN|TRAINER|LEARNER [userId] [name]}
raw=${2:-1}
id=$(user_id "$raw")
name=${3:-Test $role}
secret=${LMS_JWT_SECRET:-${JWT_SECRET:-local-dev-secret-change-me-32-bytes-min}}

encode() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }

now=$(date +%s)
header=$(printf '{"alg":"HS256","typ":"JWT"}' | encode)
claims=$(printf '{"iss":"p2-lms","aud":["p4-rag-api"],"sub":"%s","name":"%s","email":"user%s@lms.test","roles":["%s"],"iat":%d,"exp":%d}' \
  "$id" "$name" "$raw" "$role" "$now" "$((now + 28800))" | encode)
signature=$(printf '%s.%s' "$header" "$claims" | openssl dgst -sha256 -hmac "$secret" -binary | encode)
printf '%s.%s.%s\n' "$header" "$claims" "$signature"
