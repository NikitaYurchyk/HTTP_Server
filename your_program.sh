#!/bin/sh
#
# Use this script to run your program locally.

set -e

(
  cd "$(dirname "$0")"
  mvn -q -B package -Ddir=/tmp/build-http-server-java
)

exec java --enable-preview -jar /tmp/build-http-server-java/http-server.jar "$@"
