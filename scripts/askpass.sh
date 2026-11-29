#!/usr/bin/env bash
# ssh runs this when it needs a password (see SSH_ASKPASS in sync_pi.sh).
# It prints PI_PASSWORD, which sync_pi.sh loads from the git-ignored pi.env.
printf '%s\n' "$PI_PASSWORD"
