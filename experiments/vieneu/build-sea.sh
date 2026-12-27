#!/usr/bin/env bash
# Pinned upstream text frontend. A static library adds no separate ONNX Runtime.
set -euo pipefail
root="$1"
target="${2:-}"
git init "$root"
git -C "$root" remote add origin https://github.com/pnnbao97/sea-g2p.git
git -C "$root" fetch --depth 1 origin 5d805f484a5c4ec1c91b72a3ebcb65f76f64777b
git -C "$root" checkout --detach FETCH_HEAD
sed -i 's/crate-type = \["cdylib", "rlib"\]/crate-type = ["staticlib"]/' "$root/Cargo.toml"
test -s "$root/python/sea_g2p/sea_g2p.bin"
cd "$root"
args=()
if [[ -n "$target" ]]; then
  rustup target add "$target"
  args+=(--target "$target")
fi
cargo build --release --locked --no-default-features --features capi "${args[@]}"
