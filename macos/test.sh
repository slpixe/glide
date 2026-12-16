#!/bin/sh
set -eu
cd "$(dirname "$0")"
mkdir -p .build
swiftc -D TESTING -swift-version 5 -target arm64-apple-macosx15.0 -module-cache-path .build/cache \
    Sources/Protocol.swift Sources/Identity.swift Sources/LocalNetwork.swift Sources/Receiver.swift \
    Sources/QuartzMouse.swift Tests/MouseTests.swift Tests/main.swift -o .build/receiver-test
exec node Tests/receiver.mjs
