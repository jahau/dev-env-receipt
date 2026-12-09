#!/usr/bin/env sh
# Regenerates the synthetic two-machine demo in examples/ (machine-a/b snapshots, machine-a.md,
# diff.md, diff.json, compat.md, compat.json) and the expected compatibility reports in
# src/test/fixtures/compat/expected/. The probes are mocked, so the output does not depend on this
# machine.
set -eu
cd "$(dirname "$0")/.."
UPDATE_EXAMPLES=1 ./gradlew test --no-daemon --rerun --tests 'devenvreceipt.ExamplesTest' --tests 'devenvreceipt.CompatFixturesTest'
echo "Updated examples/ and src/test/fixtures/compat/expected/"
