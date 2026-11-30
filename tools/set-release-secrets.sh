#!/usr/bin/env bash
set -euo pipefail

die() {
    echo "${0##*/}: $*" >&2
    exit 1
}

(( $# == 0 )) || { echo "usage: ${0##*/}" >&2; exit 2; }

cd "$(dirname "$0")/.."

signing=${PLUGIN_SIGNING_DIR:-$HOME/develop/plugin-signing}
chain=$signing/chain.crt
key=$signing/private-encrypted.pem
[[ -f $chain ]] || die "$chain does not exist"
[[ -f $key ]] || die "$key does not exist"

properties=${GRADLE_USER_HOME:-$HOME/.gradle}/gradle.properties
[[ -f $properties ]] || die "$properties does not exist"

property() {
    local value
    value=$(sed -nE "s/^${1//./\\.}[[:space:]]*[=:][[:space:]]*//p" "$properties" | tail -n 1)
    [[ -n $value ]] || die "$1 is not set in $properties"
    printf '%s' "$value"
}

token=$(property intellijPlatformPublishingToken)

read -rsp "Passphrase of $key: " passphrase
echo
public=$(openssl x509 -in "$chain" -noout -pubkey)
[[ $(openssl pkey -in "$key" -passin stdin -pubout 2>/dev/null <<< "$passphrase") == "$public" ]] ||
    die "the passphrase does not unlock $key, or the key does not match $chain"

repo=$(gh repo view --json nameWithOwner --jq .nameWithOwner)
gh api "repos/$repo/environments/marketplace" --silent 2>/dev/null ||
    gh api --method PUT "repos/$repo/environments/marketplace" --silent

secret() {
    gh secret set "$1" --repo "$repo" --env marketplace
}

secret CERTIFICATE_CHAIN <"$chain"
secret PRIVATE_KEY <"$key"
printf '%s' "$passphrase" | secret PRIVATE_KEY_PASSWORD
printf '%s' "$token" | secret PUBLISH_TOKEN
