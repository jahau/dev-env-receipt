# Security

The privacy and execution boundaries are described in [docs/privacy.md](docs/privacy.md). In
short: only allowlisted version probes run, directly and with a timeout, from absolute `PATH`
directories, in an empty temporary directory; project scripts are never executed; nothing is
installed; environment-variable values and raw probe output are never stored; local paths are
redacted by default; snapshot files are validated strictly before `diff` uses them.

## Reporting a vulnerability

Please report security issues privately through
[GitHub Security Advisories](https://github.com/jahau/dev-env-receipt/security/advisories/new)
rather than in a public issue.
