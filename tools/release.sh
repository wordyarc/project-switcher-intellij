#!/usr/bin/env bash
set -euo pipefail

die() {
    echo "${0##*/}: $*" >&2
    exit 1
}

changelog() {
    awk "$@" CHANGELOG.md >CHANGELOG.md.tmp && mv CHANGELOG.md.tmp CHANGELOG.md
}

(( $# == 1 )) || { echo "usage: ${0##*/} <version>" >&2; exit 2; }

cd "$(dirname "$0")/.."

version=$1
tag=v$version
semver='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
released='^[0-9]+\.[0-9]+\.[0-9]+$'

[[ $version =~ $semver ]] || die "$version is not MAJOR.MINOR.PATCH"
branch=$(git ls-remote --symref origin HEAD | awk '$1 == "ref:" { sub("^refs/heads/", "", $2); print $2 }')
[[ -n $branch ]] || die "cannot read the default branch of origin"
[[ $(git branch --show-current) == "$branch" ]] || die "not on $branch"
git diff --quiet HEAD || die "uncommitted changes"
git fetch --quiet --tags origin "$branch"
head=$(git rev-parse HEAD)
[[ $head == "$(git rev-parse "origin/$branch")" ]] || die "HEAD is not origin/$branch"
git rev-parse --quiet --verify "refs/tags/$tag" >/dev/null && die "tag $tag already exists"
git ls-remote --exit-code --heads origin "release/$version" >/dev/null && die "branch release/$version already exists"

current=$(sed -n 's/^pluginVersion *= *//p' gradle.properties)
[[ -n $current ]] || die "gradle.properties has no pluginVersion"
[[ $(printf '%s\n' "$current" "$version" | sort -V | tail -n 1) == "$version" ]] ||
    die "$version is lower than pluginVersion $current"

# release.yml publishes the topmost section as the change notes, so it has to be this
# version or a placeholder such as "## 1.*.*" that becomes this version.
top=$(awk '/^## / { print substr($0, 4); exit }' CHANGELOG.md)
[[ $top == "$version" || ! $top =~ $released ]] ||
    die "CHANGELOG.md starts with the released $top, add a section for $version above it"
[[ $top == "$version" ]] || ! grep -qxF "## $version" CHANGELOG.md ||
    die "CHANGELOG.md has a $version section below $top"
awk '/^## / { if (seen++) exit; next } seen && /^[[:space:]]*- / { found = 1 } END { exit !found }' CHANGELOG.md ||
    die "the topmost section of CHANGELOG.md has no entries"

trap 'git tag -d "$tag" >/dev/null 2>&1 || true; git reset --quiet --hard "$head"' ERR

sed -i.bak -E "s/^(pluginVersion *= *).*/\1$version/" gradle.properties
rm gradle.properties.bak
changelog -v heading="## $version" '!done && /^## / { print heading; done = 1; next } { print }'
git diff --quiet -- gradle.properties CHANGELOG.md || git commit --quiet -m "Release $version" -- gradle.properties CHANGELOG.md
git tag -a -m "$tag" "$tag"

changelog -v heading="## ${version%%.*}.*.*" '!done && /^## / { print heading; print ""; done = 1 } { print }'
git commit --quiet -m "Open the changelog for the release after $version" -- CHANGELOG.md
git push --quiet --atomic origin "HEAD:refs/heads/$branch" "refs/tags/$tag"
