# Reporting a vulnerability

Use [GitHub private vulnerability reporting](https://github.com/thadhutch/mineions/security/advisories/new)
when available. If the form is unavailable, open an issue asking the maintainer
for a private contact channel. Leave the vulnerability details out of the issue.

Include the affected commit, setup, impact and smallest safe reproduction.
Remove player identifiers, addresses, credentials and private world data.

Keep online authentication and the allowlist enabled. Bind the dashboard to
loopback and keep the console port inside Docker. Back up your world before
testing changes. See the [server guide](docs/server.md#operations).
