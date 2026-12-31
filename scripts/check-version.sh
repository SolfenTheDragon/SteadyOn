#!/usr/bin/env bash
# check-version.sh TAG: stops a release whose version can't be right. Needs the full Git history.
set -euo pipefail
tag=$1
versions=gradle/libs.versions.toml
value() { sed -n "s/^$1 = \"\(.*\)\"/\1/p"; }
fail() { echo "::error::$1"; exit 1; }

name=$(value appVersionName < $versions)
code=$(value appVersionCode < $versions)
[ "$tag" = "v$name" ] || fail "The tag is $tag, but appVersionName is $name"
[[ "$code" =~ ^[1-9][0-9]*$ ]] || fail "appVersionCode is not a number: $code"
git merge-base --is-ancestor HEAD origin/main || fail "$tag is not on main"

# Android refuses an update whose code is not higher.
for old in $(git tag --list 'v*'); do
  [ "$old" = "$tag" ] && continue
  before=$(git show "$old:$versions" | value appVersionCode)
  [ "$code" -gt "$before" ] || fail "appVersionCode $code must be higher than $before, used by $old"
done
echo "Version $name, code $code"
