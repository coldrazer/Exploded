#!/usr/bin/env bash
# Deploys the Cloudflare Worker proxy. Needs a Cloudflare account (wrangler login) and an Anthropic API key.
# Idempotent: re-running reuses the KV namespace and re-deploys.
set -euo pipefail
cd "$(dirname "$0")/../proxy"
WRANGLER="npx --yes wrangler@4"

$WRANGLER whoami >/dev/null || { echo "Run: npx wrangler@4 login"; exit 1; }
npm ci --no-audit --no-fund >/dev/null
npm run --silent typecheck && npm test --silent

if grep -q 'id = "set-by-scripts-deploy_proxy-sh"' wrangler.toml; then
  echo "Creating KV namespace EXPLODED_KV..."
  KV_ID=$($WRANGLER kv namespace create EXPLODED_KV 2>&1 | grep -oE '[0-9a-f]{32}' | head -1)
  [[ -n "$KV_ID" ]] || { echo "Could not read the KV namespace id"; exit 1; }
  sed -i.bak "s/id = \"set-by-scripts-deploy_proxy-sh\"/id = \"$KV_ID\"/" wrangler.toml && rm -f wrangler.toml.bak
fi

echo "Set secrets (paste when prompted; input is hidden by wrangler):"
$WRANGLER secret put ANTHROPIC_API_KEY
if ! $WRANGLER secret list 2>/dev/null | grep -q TOKEN_SIGNING_KEY; then
  openssl rand -hex 32 | $WRANGLER secret put TOKEN_SIGNING_KEY
fi

if [[ "${EXPLODED_SET_EVAL_KEY:-0}" == "1" ]]; then
  echo "Set EVAL_KEY (24+ characters) for scripts/eval.py:"
  $WRANGLER secret put EVAL_KEY
fi

$WRANGLER deploy
URL=$($WRANGLER deployments list 2>/dev/null | grep -oE 'https://[^ ]+workers\.dev' | head -1 || true)
echo
echo "Deployed. Health check:"
[[ -n "$URL" ]] && curl -fsS "$URL/health" && echo
echo "Put the URL in local.properties:  exploded.proxyUrl=${URL:-https://exploded-proxy.<you>.workers.dev}"
echo "Rollback: npx wrangler@4 rollback"
