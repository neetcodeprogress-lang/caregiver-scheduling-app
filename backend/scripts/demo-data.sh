#!/usr/bin/env bash
# Fills the running stack with demo data: three caregivers with weekly availability, and three weeks of
# care logs about one (fictional) person. Run it again right before a demo so the logs stay inside the
# 30-day window the AI features read.
#
# Usage: scripts/demo-data.sh      (local stack, after `docker compose up -d`)
#
# WARNING: replaces ALL care logs and the three caregivers' availability. Run it on the machine running
# the stack: care logs are written straight to MongoDB (the API would stamp every log with "now").
set -euo pipefail

GATEWAY=${GATEWAY:-http://localhost:8181}
KEYCLOAK=${KEYCLOAK:-http://localhost:8080}
REALM=${REALM:-caregiver-parent}
CLIENT=${CLIENT:-caregiver-ui-client}
PASSWORD=${PASSWORD:-password}
KEYCLOAK_ADMIN=${KEYCLOAK_ADMIN:-admin}
KEYCLOAK_ADMIN_PASSWORD=${KEYCLOAK_ADMIN_PASSWORD:-admin}
MONGO_CONTAINER=${MONGO_CONTAINER:-mongo-carelog}
DEMO_TZ=${DEMO_TZ:-America/Chicago}   # times below are wall-clock times in this zone (same as ai.timezone)

py_json() { python3 -c "import sys,json;d=json.load(sys.stdin);print($1)"; }

token() {
  curl -sf -d client_id="$CLIENT" -d username="$1" -d password="$PASSWORD" -d grant_type=password -d scope=openid \
    "$KEYCLOAK/realms/$REALM/protocol/openid-connect/token" | py_json 'd["access_token"]'
}

echo "Keycloak users"
ADMIN_TOKEN=$(curl -sf -d client_id=admin-cli -d username="$KEYCLOAK_ADMIN" -d password="$KEYCLOAK_ADMIN_PASSWORD" \
  -d grant_type=password "$KEYCLOAK/realms/master/protocol/openid-connect/token" | py_json 'd["access_token"]')
# Also in realms/caregiver-parent-realm.json, but that file is only imported into a fresh Keycloak
ensure_user() { # <username> <first name> <phone>
  local found; found=$(curl -sf -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$KEYCLOAK/admin/realms/$REALM/users?username=$1&exact=true" | py_json 'len(d)')
  if [[ $found -gt 0 ]]; then echo "  $1 already exists"; return; fi
  curl -sf -o /dev/null -X POST -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
    "$KEYCLOAK/admin/realms/$REALM/users" -d "{
      \"username\": \"$1\", \"firstName\": \"$2\", \"lastName\": \"Test\", \"email\": \"$1@example.com\",
      \"emailVerified\": true, \"enabled\": true,
      \"attributes\": {\"user-type\": [\"CAREGIVER\"], \"phone-number\": [\"$3\"]},
      \"credentials\": [{\"type\": \"password\", \"value\": \"$PASSWORD\", \"temporary\": false}]}"
  echo "  created $1 (password: $PASSWORD)"
}
ensure_user caregiver2 Cora 555-0102
ensure_user caregiver3 Cody 555-0103

echo "User service"
# Users are added to user-service the first time they load their profile (normally on login)
declare -A TOKENS KCIDS
for user in manager1 caregiver1 caregiver2 caregiver3; do
  TOKENS[$user]=$(token "$user")
  KCIDS[$user]=$(curl -sf -H "Authorization: Bearer ${TOKENS[$user]}" "$GATEWAY/api/user/profile" | py_json 'd["keycloakId"]')
  echo "  $user synced"
done

echo "Availability"
# Every day is sent, so days left empty are cleared and re-running gives exactly this week.
# caregiver1 keeps Monday 09-17, which is what the smoke test sets too.
set_week() { # <username> <MON> <TUE> <WED> <THU> <FRI> <SAT> <SUN>, each "HH:MM-HH:MM" or "-"
  local user=$1; shift
  local body; body=$(python3 - "$@" <<'EOF'
import sys, json
days = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"]
week = []
for day, hours in zip(days, sys.argv[1:]):
    start, end = hours.split("-") if hours != "-" else (None, None)
    week.append({"day": day, "start": start, "end": end})
print(json.dumps(week))
EOF
)
  curl -sf -o /dev/null -X POST -H "Authorization: Bearer ${TOKENS[$user]}" -H "Content-Type: application/json" \
    "$GATEWAY/api/schedule/availability/batch" -d "$body"
  echo "  $user: $*"
}
#                   MON          TUE          WED          THU          FRI          SAT          SUN
set_week caregiver1 09:00-17:00  07:00-15:00  07:00-15:00  -            07:00-13:00  -            -
set_week caregiver2 13:00-21:00  -            12:00-20:00  08:00-16:00  -            09:00-17:00  -
set_week caregiver3 -            14:00-22:00  -            15:00-23:00  12:00-20:00  16:00-22:00  08:00-20:00

echo "Care logs"
# Who wrote each log goes by the time of day: caregiver1 mornings, caregiver2 afternoons, caregiver3 nights
DOCS=$(DEMO_TZ=$DEMO_TZ \
  A1="${KCIDS[caregiver1]}" A2="${KCIDS[caregiver2]}" A3="${KCIDS[caregiver3]}" python3 <<'EOF'
import json, os
from datetime import datetime, timedelta, time
from zoneinfo import ZoneInfo

zone = ZoneInfo(os.environ["DEMO_TZ"])
now = datetime.now(zone)
authors = {1: (os.environ["A1"], "caregiver1@example.com"),
           2: (os.environ["A2"], "caregiver2@example.com"),
           3: (os.environ["A3"], "caregiver3@example.com")}

# (days ago, local time, category, description)
LOGS = [
    (20, "08:15", "FOOD", "Oatmeal with banana, ate the whole bowl. Good appetite this morning."),
    (20, "18:30", "FOOD", "Only ate a few bites of the pork chop at dinner. Said it was too hard to chew."),
    (19, "14:00", "HYDRATION", "About half a glass of water since lunch. Kept saying she wasn't thirsty."),
    (19, "21:00", "MEDICATION", "Evening pills taken, but she argued about them for 10 minutes. Took them once mixed into applesauce."),
    (18, "03:10", "SLEEP", "Up at 3am, confused about where she was. Settled after 20 minutes with the lamp on."),
    (17, "15:30", "OTHER", "Restless and pacing around 4pm, asked to \"go home\" several times. Calmed down when I put on her old Sinatra records."),
    (16, "12:30", "FOOD", "Chicken noodle soup for lunch, finished it and asked for more."),
    (15, "16:00", "HYDRATION", "Drank a full mug of warm decaf tea with honey. Much easier than plain water."),
    (15, "23:40", "RESTROOM", "Two bathroom trips between 11pm and 1am. Had a lot of tea late afternoon."),
    (13, "10:00", "OTHER", "20 minute walk in the garden. Talked about her roses the whole time, good mood all afternoon."),
    (12, "07:00", "SLEEP", "Slept through the night, 9:30pm to 6:45am. First full night this week."),
    (12, "15:30", "SLEEP", "Napped 2.5 hours after lunch, 1 to 3:30pm."),
    (11, "04:00", "SLEEP", "Awake from 2 to 4am, wandering to the kitchen. Long nap yesterday afternoon."),
    (10, "18:15", "FOOD", "Dinner: meatloaf and mashed potatoes, ate about half. Ate the potatoes first, left most of the meat."),
    (9, "11:00", "HYDRATION", "Tried water with lemon slices and a straw, drank 2 glasses before noon."),
    (8, "21:00", "MEDICATION", "Evening pills taken with applesauce, no fuss."),
    (7, "16:15", "OTHER", "Agitated late afternoon again, upset about her purse. Folding towels together helped her settle."),
    (6, "08:00", "FOOD", "Scrambled eggs and toast, ate everything."),
    (5, "10:30", "OTHER", "Walked to the mailbox and back, then sat on the porch. Cheerful at lunch."),
    (4, "07:00", "SLEEP", "Slept through the night. No nap yesterday, short walk in the morning."),
    (3, "18:30", "FOOD", "Barely touched dinner (baked fish). Said she was tired. Had a big lunch."),
    (2, "15:00", "HYDRATION", "Only a few sips of water all afternoon, lips looked dry. Got her to drink a cup of tea."),
    (1, "01:15", "RESTROOM", "Bathroom trip at 1am, a bit unsteady walking back. Hallway night light was off."),
    (0, "09:00", "MEDICATION", "Morning pills taken with breakfast, no problems."),
]

docs = []
for days_ago, hhmm, category, description in LOGS:
    day = (now - timedelta(days=days_ago)).date()
    when = datetime.combine(day, time.fromisoformat(hhmm), zone)
    when = min(when, now - timedelta(minutes=10))  # today's entry may not have happened yet
    hour = when.hour
    author = authors[1] if 6 <= hour < 13 else authors[2] if 13 <= hour < 22 else authors[3]
    stamp = {"$date": when.astimezone(ZoneInfo("UTC")).isoformat().replace("+00:00", "Z")}
    docs.append({"category": category, "description": description,
                 "authorKeycloakId": author[0], "authorEmail": author[1],
                 "createdAt": stamp, "modifiedAt": stamp,
                 "_class": "com.caregiver.carelogservice.model.CareLog"})
print(json.dumps(docs))
EOF
)
docker exec -e DOCS="$DOCS" "$MONGO_CONTAINER" mongosh --quiet carelog-service --eval '
  const removed = db.careLog.deleteMany({}).deletedCount;
  const added = db.careLog.insertMany(EJSON.parse(process.env.DOCS)).insertedIds;
  print("  removed " + removed + " old logs, added " + Object.keys(added).length + " demo logs");'

echo
echo "Done. Log in as manager1, caregiver1, caregiver2 or caregiver3 (password: $PASSWORD)."
