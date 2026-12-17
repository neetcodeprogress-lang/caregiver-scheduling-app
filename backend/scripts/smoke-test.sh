#!/usr/bin/env bash
# End-to-end smoke test through the API gateway.
# Usage: scripts/smoke-test.sh            (local stack)
#        GATEWAY=http://homelab:8181 KEYCLOAK=http://homelab:8080 scripts/smoke-test.sh
#        MAILPIT= scripts/smoke-test.sh    (skip the email check, e.g. when real SMTP is set up)
#        AI=1 scripts/smoke-test.sh        (also asks Claude for suggestions, a question and a schedule; a few cents)
# Locally the care log it creates is deleted again at the end (needs the mongo-carelog container).
# Needs the test users from realms/caregiver-parent-realm.json (manager1 / caregiver1).
set -uo pipefail

GATEWAY=${GATEWAY:-http://localhost:8181}
KEYCLOAK=${KEYCLOAK:-http://localhost:8080}
REALM=${REALM:-caregiver-parent}
CLIENT=${CLIENT:-caregiver-ui-client}
PASSWORD=${PASSWORD:-password}
MAILPIT=${MAILPIT-http://localhost:8025}

pass=0; fail=0
BODY=$(mktemp); trap 'rm -f "$BODY"' EXIT

token() {
  curl -s -d client_id="$CLIENT" -d username="$1" -d password="$PASSWORD" -d grant_type=password -d scope=openid \
    "$KEYCLOAK/realms/$REALM/protocol/openid-connect/token" | python3 -c 'import sys,json;print(json.load(sys.stdin)["access_token"])'
}

# check <name> <expected status regex> <curl args...>
check() {
  local name=$1 want=$2; shift 2
  local got; got=$(curl -s -o "$BODY" -w '%{http_code}' "$@")
  if [[ $got =~ ^($want)$ ]]; then pass=$((pass+1)); printf '  PASS  %-48s %s\n' "$name" "$got"
  else fail=$((fail+1)); printf '  FAIL  %-48s got %s, want %s  %s\n' "$name" "$got" "$want" "$(head -c 200 "$BODY")"; fi
}
# body_is <name> <expected body>: checks the body of the last check
body_is() {
  if [[ $(cat "$BODY") == "$2" ]]; then pass=$((pass+1)); printf '  PASS  %-48s %s\n' "$1" "$2"
  else fail=$((fail+1)); printf '  FAIL  %-48s got "%s", want "%s"\n' "$1" "$(head -c 200 "$BODY")" "$2"; fi
}
json() { python3 -c "import sys,json;d=json.load(open('$BODY'));print($1)"; }

MT=$(token manager1)   || { echo "Cannot get token for manager1"; exit 1; }
CT=$(token caregiver1) || { echo "Cannot get token for caregiver1"; exit 1; }
M=(-H "Authorization: Bearer $MT"); C=(-H "Authorization: Bearer $CT"); J=(-H "Content-Type: application/json")
MONDAY=$(date -d 'next monday' +%F)

echo "Auth"
check "no token is rejected"                    401 "$GATEWAY/api/user"
check "bad token is rejected"                   401 -H "Authorization: Bearer nope" "$GATEWAY/api/user"

echo "User service"
check "manager profile (JIT sync)"              200 "${M[@]}" "$GATEWAY/api/user/profile"
MKID=$(json 'd["keycloakId"]'); MTITLE=$(json 'd["title"]')
check "caregiver profile (JIT sync)"            200 "${C[@]}" "$GATEWAY/api/user/profile"
CID=$(json 'd["id"]'); CKID=$(json 'd["keycloakId"]'); CTITLE=$(json 'd["title"]')
[[ $MTITLE == MANAGER && $CTITLE == CAREGIVER ]] && { pass=$((pass+1)); echo "  PASS  titles come from the token                     $MTITLE / $CTITLE"; } \
  || { fail=$((fail+1)); echo "  FAIL  titles come from the token                     got $MTITLE / $CTITLE"; }
check "list users"                              200 "${M[@]}" "$GATEWAY/api/user"
check "get caregiver by id"                     200 "${M[@]}" "$GATEWAY/api/user/$CID"
check "unknown user id"                         404 "${M[@]}" "$GATEWAY/api/user/999999"

echo "Availability"
check "caregiver saves Monday 09-17"            '2..' "${C[@]}" "${J[@]}" -H "X-User-Id: $CKID" -X POST "$GATEWAY/api/schedule/availability/batch" \
  -d '[{"day":"MONDAY","start":"09:00","end":"17:00"}]'
check "caregiver reads own availability"        200 "${C[@]}" -H "X-User-Id: $CKID" "$GATEWAY/api/schedule/availability/me"
check "manager reads caregiver availability"    200 "${M[@]}" "$GATEWAY/api/schedule/availability/$CKID"
check "caregiver can't read others' availability" 403 "${C[@]}" "$GATEWAY/api/schedule/availability/$MKID"
check "manager lists everyone's availability"    200 "${M[@]}" "$GATEWAY/api/schedule/availability"
check "caregiver can't list everyone's availability" 403 "${C[@]}" -H "X-User-Title: MANAGER" "$GATEWAY/api/schedule/availability"

# Newest email in Mailpit before the shift is created, so the check below only looks at new ones
newest_email() { curl -s "$MAILPIT/api/v1/messages?limit=1" | python3 -c 'import sys,json;m=json.load(sys.stdin)["messages"];print(m[0]["ID"] if m else "")'; }
[[ -n $MAILPIT ]] && BEFORE_EMAIL=$(newest_email)

echo "Shifts"
shift_body() { echo "{\"userId\":$CID,\"date\":\"$MONDAY\",\"start\":\"$1\",\"end\":\"$2\"}"; }
check "manager creates shift in availability"   '2..' "${M[@]}" "${J[@]}" -H "X-User-Title: MANAGER" -X POST "$GATEWAY/api/schedule/shift" -d "$(shift_body 10:00 12:00)"
check "shift outside availability is rejected"  400 "${M[@]}" "${J[@]}" -H "X-User-Title: MANAGER" -X POST "$GATEWAY/api/schedule/shift" -d "$(shift_body 18:00 20:00)"
body_is "  ...and says why"                             "Shift time is outside caregiver availability"
check "overlapping shift is rejected"           409 "${M[@]}" "${J[@]}" -H "X-User-Title: MANAGER" -X POST "$GATEWAY/api/schedule/shift" -d "$(shift_body 11:00 13:00)"
body_is "  ...and says why"                             "Shift overlaps with an existing scheduled shift"
check "caregiver can't create shifts"           403 "${C[@]}" "${J[@]}" -H "X-User-Title: CAREGIVER" -X POST "$GATEWAY/api/schedule/shift" -d "$(shift_body 14:00 15:00)"
check "caregiver sees own shifts"               200 "${C[@]}" -H "X-User-Id: $CKID" "$GATEWAY/api/schedule/shift/me"
SID=$(json '[s["id"] for s in d if s["date"]=="'"$MONDAY"'"][-1] if d else ""')
check "manager lists all shifts"                200 "${M[@]}" "$GATEWAY/api/schedule/shift"
check "manager deletes the shift"               '2..' "${M[@]}" -X DELETE "$GATEWAY/api/schedule/shift/${SID:-0}"

if [[ -n $MAILPIT ]]; then
  echo "Email"
  # The shift email goes schedule-service -> Kafka -> notification-service -> SMTP, so give it a few seconds
  want_subject="New shift on $(date -d "$MONDAY" '+%A, %B %-d, %Y')"
  got_subject=""
  for _ in $(seq 15); do
    got_subject=$(curl -s "$MAILPIT/api/v1/messages?limit=10" | BEFORE="$BEFORE_EMAIL" python3 -c '
import sys, json, os
for m in json.load(sys.stdin)["messages"]:
    if m["ID"] == os.environ["BEFORE"]: break
    if any(t["Address"] == "caregiver1@example.com" for t in m["To"]): print(m["Subject"]); break')
    [[ -n $got_subject ]] && break
    sleep 1
  done
  if [[ $got_subject == "$want_subject" ]]; then pass=$((pass+1)); printf '  PASS  %-48s %s\n' "caregiver is emailed about the new shift" "$got_subject"
  else fail=$((fail+1)); printf '  FAIL  %-48s got "%s", want "%s"\n' "caregiver is emailed about the new shift" "$got_subject" "$want_subject"; fi
fi

echo "Care logs"
check "create care log"                         '2..' "${C[@]}" "${J[@]}" -X POST "$GATEWAY/api/carelog" -d '{"category":"HYDRATION","description":"smoke test: 1 glass of water"}'
check "manager can't create care logs"         403 "${M[@]}" "${J[@]}" -X POST "$GATEWAY/api/carelog" -d '{"category":"HYDRATION","description":"smoke test: manager log"}'
check "list care logs"                          200 "${C[@]}" "$GATEWAY/api/carelog"
AUTHOR=$(json 'next(l["authorKeycloakId"] for l in d if l["description"]=="smoke test: 1 glass of water")')
[[ $AUTHOR == "$CKID" ]] && { pass=$((pass+1)); echo "  PASS  care log records its author                     $AUTHOR"; } \
  || { fail=$((fail+1)); echo "  FAIL  care log records its author                     got $AUTHOR, want $CKID"; }
check "list care logs from the last 30 days"    200 "${C[@]}" "$GATEWAY/api/carelog?days=30"
RECENT=$(json 'any(l["description"]=="smoke test: 1 glass of water" for l in d)')
[[ $RECENT == True ]] && { pass=$((pass+1)); echo "  PASS  the new log is in the last 30 days              $RECENT"; } \
  || { fail=$((fail+1)); echo "  FAIL  the new log is in the last 30 days              got $RECENT"; }
check "days out of range is rejected"           400 "${C[@]}" "$GATEWAY/api/carelog?days=0"

echo "AI"
# Free check: the gateway routes /api/ai to ai-service, which only accepts POST
check "suggestions are POST only (route works)" 405 "${C[@]}" "$GATEWAY/api/ai/carelog-suggestions"
check "questions are POST only (route works)"   405 "${C[@]}" "$GATEWAY/api/ai/carelog-question"
# Free too: an empty question is rejected before any logs are loaded or Claude is asked
check "empty question is rejected"              400 "${C[@]}" "${J[@]}" -X POST "$GATEWAY/api/ai/carelog-question" -d '{"question":"  "}'
body_is "  ...and says why"                             "Type a question first."
check "schedule suggestions are POST only"      405 "${M[@]}" "$GATEWAY/api/ai/shift-suggestions"
check "caregiver can't get schedule suggestions" 403 "${C[@]}" "${J[@]}" -X POST "$GATEWAY/api/ai/shift-suggestions" -d "{\"weekStart\":\"$MONDAY\"}"
body_is "  ...and says why"                             "Only managers can get schedule suggestions."
if [[ -n ${AI:-} ]]; then
  # Calls Claude for real (costs a few cents): AI=1 scripts/smoke-test.sh
  check "caregiver gets care log suggestions"   200 "${C[@]}" -X POST --max-time 120 "$GATEWAY/api/ai/carelog-suggestions"
  COUNT=$(json 'len(d["suggestions"])')
  [[ $COUNT -gt 0 ]] && { pass=$((pass+1)); echo "  PASS  Claude made suggestions                         $COUNT"; } \
    || { fail=$((fail+1)); echo "  FAIL  Claude made suggestions                         got $COUNT"; }
  check "caregiver asks a question"             200 "${C[@]}" "${J[@]}" -X POST --max-time 120 "$GATEWAY/api/ai/carelog-question" \
    -d '{"question":"How much water has she been drinking?"}'
  ANSWER=$(json 'len(d["answer"] or "")')
  [[ $ANSWER -gt 0 ]] && { pass=$((pass+1)); echo "  PASS  Claude answered                                $ANSWER chars"; } \
    || { fail=$((fail+1)); echo "  FAIL  Claude answered                                got an empty answer"; }
  # Only asks for a plan; none of the suggested shifts are created
  check "manager gets schedule suggestions"     200 "${M[@]}" "${J[@]}" -X POST --max-time 120 "$GATEWAY/api/ai/shift-suggestions" \
    -d "{\"weekStart\":\"$MONDAY\"}"
  PLANNED=$(json 'len(d["shifts"])')
  [[ $PLANNED -gt 0 ]] && { pass=$((pass+1)); echo "  PASS  Claude planned shifts                          $PLANNED (left out: $(json 'd["skipped"]'))"; } \
    || { fail=$((fail+1)); echo "  FAIL  Claude planned shifts                          got $PLANNED; message: $(json 'd["message"]')"; }
else
  echo "  SKIP  Claude calls (cost money; run with AI=1)"
fi

# Remove the care log this test created, so the logs page doesn't fill up with them.
# There's no delete endpoint, so this goes straight to MongoDB, which only works on the machine running the stack.
if [[ $GATEWAY == *localhost* ]] && docker ps --format '{{.Names}}' 2>/dev/null | grep -qx mongo-carelog; then
  docker exec mongo-carelog mongosh --quiet carelog-service \
    --eval 'db.careLog.deleteMany({description: "smoke test: 1 glass of water"})' >/dev/null \
    && echo "(removed the smoke test care log)"
fi

echo
echo "$pass passed, $fail failed"
[[ $fail -eq 0 ]]
