#!/bin/sh
# Maven wrapper (script only). Downloads the Maven version pinned in
# .mvn/wrapper/maven-wrapper.properties once into ~/.m2/wrapper/dists and runs it.
# Set MVNW_REPOURL to use a mirror (it replaces https://repo.maven.apache.org/maven2).
set -eu

basedir=$(cd "$(dirname "$0")" && pwd)
props="$basedir/.mvn/wrapper/maven-wrapper.properties"
[ -f "$props" ] || { echo "mvnw: $props not found" >&2; exit 1; }

url=$(sed -n 's/^distributionUrl=//p' "$props" | tr -d '\r')
if [ -n "${MVNW_REPOURL:-}" ]; then
  url="${MVNW_REPOURL%/}/${url#*/maven2/}"
fi
zip_name=${url##*/}
dist_name=${zip_name%-bin.zip}
home="${MAVEN_USER_HOME:-$HOME/.m2}/wrapper/dists/$dist_name"
mvn_home="$home/$dist_name"

if [ ! -x "$mvn_home/bin/mvn" ]; then
  mkdir -p "$home"
  tmp=$(mktemp -d "$home/.download.XXXXXX")
  trap 'rm -rf "$tmp"' EXIT
  echo "mvnw: downloading $url" >&2
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "$tmp/$zip_name" "$url"
  elif command -v wget >/dev/null 2>&1; then
    wget -q -O "$tmp/$zip_name" "$url"
  else
    echo "mvnw: curl or wget is required" >&2; exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -q "$tmp/$zip_name" -d "$tmp"
  else
    (cd "$tmp" && jar xf "$zip_name")
  fi
  chmod +x "$tmp/$dist_name/bin/mvn"
  rm -rf "$mvn_home"
  mv "$tmp/$dist_name" "$mvn_home"
fi

MAVEN_PROJECTBASEDIR=${MAVEN_BASEDIR:-$basedir}
export MAVEN_PROJECTBASEDIR
exec "$mvn_home/bin/mvn" "$@"
