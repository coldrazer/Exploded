#!/usr/bin/env bash
# Pre-generates the prompts judges are most likely to try, so they are instant cache hits.
#   scripts/warm_cache.sh https://exploded-proxy.<you>.workers.dev
set -euo pipefail
BASE="${1:?usage: warm_cache.sh <proxy base url>}"
TOKEN=$(curl -fsS -X POST "$BASE/register" -H 'content-type: application/json' -d '{}' | python3 -c 'import json,sys;print(json.load(sys.stdin)["token"])')
PROMPTS=(
  "How does a toaster work?" "How does a door lock work?" "How does a bicycle derailleur work?"
  "How does a refrigerator work?" "How does a car transmission work?" "How does a helicopter rotor work?"
  "How does a sewing machine work?" "How does a mechanical keyboard work?" "How does a fountain pen work?"
  "How does a combination lock work?" "How does a microwave oven work?" "How does a blender work?"
  "How does an electric toothbrush work?" "How does a drone work?" "How does a disc brake work?"
  "How does a car alternator work?" "How does a turbocharger work?" "How does a jackhammer work?"
  "How does a water heater work?" "How does a stapler work?" "How does a record player work?"
  "How does a pressure cooker work?" "How does a solar panel work?" "How does a washing machine work?"
  "How does a vacuum cleaner work?" "How does a 3D printer work?" "How does an air conditioner work?"
  "How does a garage door opener work?" "How does a ceiling light dimmer work?" "How does a telescope work?"
)
ok=0; fail=0
for p in "${PROMPTS[@]}"; do
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE/generate" \
    -H "authorization: Bearer $TOKEN" -H 'content-type: application/json' \
    --data "$(python3 -c 'import json,sys;print(json.dumps({"prompt":sys.argv[1]}))' "$p")")
  printf '%s  %s\n' "$code" "$p"
  [[ "$code" == 200 ]] && ok=$((ok+1)) || fail=$((fail+1))
done
echo "warmed $ok, failed $fail (each token may generate 20/day; re-run tomorrow or with a second token for the rest)"
