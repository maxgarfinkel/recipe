#!/usr/bin/env bash
# Pinned command-line tools for the local quality gates (H10): lefthook, gitleaks, osv-scanner.
# Each is a release binary from GitHub, checked against the SHA-256 pinned below, kept in
# .tools/<name>-<version>/ (gitignored). Nothing is installed system-wide and no package manager is needed.
#
# Usage: scripts/harness/tools.sh install          # download every tool that is missing
#        scripts/harness/tools.sh path <name>      # print where the binary goes; fails if it isn't installed
#        scripts/harness/tools.sh <name> [args...] # run the tool, downloading it if missing
#
# To upgrade a tool: change its version and its four checksums (from the release's checksums file).
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
tools_dir="$root/.tools"

TOOLS="lefthook gitleaks osv-scanner"

LEFTHOOK_VERSION=2.3.1
GITLEAKS_VERSION=8.30.1
OSV_SCANNER_VERSION=2.7.1

platform() {
  local os arch
  case "$(uname -s)" in
    Darwin) os=darwin ;;
    Linux)  os=linux ;;
    *) echo "tools.sh: unsupported OS $(uname -s)" >&2; exit 1 ;;
  esac
  case "$(uname -m)" in
    arm64|aarch64) arch=arm64 ;;
    x86_64|amd64)  arch=amd64 ;;
    *) echo "tools.sh: unsupported CPU $(uname -m)" >&2; exit 1 ;;
  esac
  echo "$os-$arch"
}

# Sets: version, url, sha256, archive (tar.gz member to extract, or empty for a bare binary).
describe() {
  local name="$1" plat; plat="$(platform)"
  archive=""
  case "$name" in
    lefthook)
      version=$LEFTHOOK_VERSION
      local asset
      case "$plat" in
        darwin-arm64) asset=MacOS_arm64;  sha256=02241e2de60b2053076fc428cefcdaa9abb64351e6ec7c583f336c3f1b72c097 ;;
        darwin-amd64) asset=MacOS_x86_64; sha256=f7af883f4ac0ff70ad8e2851ce6af8ef4957c467c76dbe4a3f4b620a184eed18 ;;
        linux-arm64)  asset=Linux_arm64;  sha256=c09882b5859bdb9c277a2ef3471c86a32073f2ae0a06bf4537afb7bcb9ab60e0 ;;
        linux-amd64)  asset=Linux_x86_64; sha256=1e533535a5c66244be354d853c7bea61e2de741c71f72b929b3b1beddd3350ef ;;
      esac
      url="https://github.com/evilmartians/lefthook/releases/download/v$version/lefthook_${version}_$asset" ;;
    gitleaks)
      version=$GITLEAKS_VERSION
      local asset
      case "$plat" in
        darwin-arm64) asset=darwin_arm64; sha256=b40ab0ae55c505963e365f271a8d3846efbc170aa17f2607f13df610a9aeb6a5 ;;
        darwin-amd64) asset=darwin_x64;   sha256=dfe101a4db2255fc85120ac7f3d25e4342c3c20cf749f2c20a18081af1952709 ;;
        linux-arm64)  asset=linux_arm64;  sha256=e4a487ee7ccd7d3a7f7ec08657610aa3606637dab924210b3aee62570fb4b080 ;;
        linux-amd64)  asset=linux_x64;    sha256=551f6fc83ea457d62a0d98237cbad105af8d557003051f41f3e7ca7b3f2470eb ;;
      esac
      url="https://github.com/gitleaks/gitleaks/releases/download/v$version/gitleaks_${version}_$asset.tar.gz"
      archive=gitleaks ;;
    osv-scanner)
      version=$OSV_SCANNER_VERSION
      local asset=${plat/-/_}
      case "$plat" in
        darwin-arm64) sha256=b22c02877a811c8f78956e8643efa554932b7378f590d13f8e97d4e9448a29f3 ;;
        darwin-amd64) sha256=b8420d5485ba792626315f1bf9a5a2046e971d38eea75bf9090c38852dbc3b1b ;;
        linux-arm64)  sha256=983d22fbad9724514e3fcc6acc83b5fa64c5ffa6b0d9f510028f22c1b223ff81 ;;
        linux-amd64)  sha256=fb7dab19a8bd9bbe5c3189f09d4b7ee1820c9553a23bac202648a56efd2f6ee8 ;;
      esac
      url="https://github.com/google/osv-scanner/releases/download/v$version/osv-scanner_$asset" ;;
    *) echo "tools.sh: unknown tool '$name' (known: $TOOLS)" >&2; exit 2 ;;
  esac
}

sha256_of() {
  if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1
  else shasum -a 256 "$1" | cut -d' ' -f1; fi
}

bin_path() { describe "$1"; echo "$tools_dir/$1-$version/$1"; }

ensure() {
  local name="$1" bin; bin="$(bin_path "$name")"
  [ -x "$bin" ] && return 0
  describe "$name"
  local dir tmp; dir="$(dirname "$bin")"; tmp="$(mktemp -d)"
  echo "tools.sh: downloading $name $version" >&2
  if ! curl -fsSL --retry 2 -o "$tmp/download" "$url"; then
    echo "tools.sh: download failed: $url" >&2; rm -rf "$tmp"; exit 1
  fi
  local got; got="$(sha256_of "$tmp/download")"
  if [ "$got" != "$sha256" ]; then
    echo "tools.sh: checksum mismatch for $name $version: expected $sha256, got $got" >&2; rm -rf "$tmp"; exit 1
  fi
  mkdir -p "$dir"
  if [ -n "$archive" ]; then
    tar -xzf "$tmp/download" -C "$tmp" "$archive"
    mv "$tmp/$archive" "$bin"
  else
    mv "$tmp/download" "$bin"
  fi
  chmod +x "$bin"
  rm -rf "$tmp"
}

cmd="${1:-}"
case "$cmd" in
  install)
    for t in $TOOLS; do ensure "$t"; echo "  $t $( describe "$t"; echo "$version" )  $(bin_path "$t")"; done ;;
  path)
    bin="$(bin_path "$2")"; echo "$bin"; [ -x "$bin" ] ;;
  ""|-h|--help)
    sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'; exit 2 ;;
  *)
    shift; ensure "$cmd"; exec "$(bin_path "$cmd")" "$@" ;;
esac
