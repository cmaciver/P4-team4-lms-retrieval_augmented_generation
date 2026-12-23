#!/usr/bin/env bash
# Sends fake M4 enrollment messages.
#   confirmed ENROLLMENT_ID LEARNER_ID COURSE_ID
#   completed ENROLLMENT_ID LEARNER_ID COURSE_ID
#   cancelled ENROLLMENT_ID LEARNER_ID COURSE_ID
#   validate ENROLLMENT_ID LEARNER_ID COURSE_ID
# LEARNER_ID is a UUID or number
# KAFKA_PRODUCER overrides the producer command
set -euo pipefail

[ $# -eq 4 ] || { sed -n '2,8s/^# \{0,1\}//p' "$0"; exit 1; }
case $1 in
  confirmed) topic=enrollment.events type=EnrollmentConfirmed key=$3 ;;
  completed) topic=enrollment.events type=EnrollmentCompleted key=$3 ;;
  cancelled) topic=enrollment.events type=EnrollmentCancelled key=$3 ;;
  validate)  topic=enrollment.commands type=ValidateCourse key=$2 ;;
  *) echo "unknown message: $1" >&2; exit 1 ;;
esac

hex() { openssl rand -hex "$1"; }
# short numbers become 00000000-0000-0000-0000-<hex>
user_id() { case $1 in *-*) echo "$1" ;; *) printf '00000000-0000-0000-0000-%012x' "$1" ;; esac; }
uuid="$(hex 4)-$(hex 2)-$(hex 2)-$(hex 2)-$(hex 6)"
message=$(printf '{"eventId":"%s","eventType":"%s","schemaVersion":1,"occurredAt":"%s","traceId":"%s","payload":{"sagaId":"saga-%s","enrollmentId":%d,"learnerId":"%s","courseId":%d}}' \
  "$uuid" "$type" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$(hex 16)" "$2" "$2" "$(user_id "$3")" "$4")

here="$(cd "$(dirname "$0")" && pwd)"
producer=${KAFKA_PRODUCER:-docker compose -f $here/compose.yml exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --property parse.key=true --property key.separator=|}
printf '%s|%s\n' "$key" "$message" | $producer --topic "$topic"
echo "sent $type for enrollment $2"
