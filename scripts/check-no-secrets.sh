#!/usr/bin/env bash
# Fails if signing keys, credentials or production ad IDs are tracked in git.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

fail=0
tracked=$(git ls-files)

if echo "$tracked" | grep -Ei '\.(jks|keystore|p12|pem)$|(^|/)keystore\.properties$|(^|/)local\.properties$|service-account.*\.json$|play-service-account.*\.json$|(^|/)\.env$'; then
  echo "ERROR: secret-bearing files are tracked (listed above)."
  fail=1
fi

# AdMob IDs may only live in app/admob.properties (the owner's publisher) or be Google's test publisher.
if git grep -nE 'ca-app-pub-[0-9]{16}' -- ':!scripts/check-no-secrets.sh' ':!app/admob.properties' | grep -v 'ca-app-pub-3940256099942544'; then
  echo "ERROR: a non-test AdMob ID is committed (listed above)."
  fail=1
fi

if git grep -nE -- '-----BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY-----' -- ':!scripts/check-no-secrets.sh'; then
  echo "ERROR: a private key is committed."
  fail=1
fi

if [ "$fail" -eq 0 ]; then echo "Secret scan passed."; fi
exit "$fail"
