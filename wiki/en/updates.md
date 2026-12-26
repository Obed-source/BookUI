# Updates

The plugin looks for new official versions in its [releases](https://github.com/Obed-source/BookUI/releases), at start and every 12 hours.

```yaml
updates:
  check: true
  auto-update: false
```

| `check` | `auto-update` | What happens |
|---|---|---|
| `true` | `false` | The console and the operators are told, with the link |
| `true` | `true` | It is also downloaded, and installed the next time the server starts |
| `false` | any | Nothing. The plugin never connects to GitHub |

`/bookui info` shows it too.

## How it is installed

The download is checked against the SHA-256 that GitHub gives for it, and left in `plugins/update/` with the name of the jar you have. The server itself puts it in place at its next start. The plugin never restarts the server.

Your settings, messages and books stay. [Configuration](configuration.md) explains how new options are added.

## By hand

Stop the server, replace the jar in `plugins/` and start it again.

## Snapshots

The releases marked as **Pre-release** are test builds of work in progress. The plugin never offers or installs them. Someone on a snapshot is offered the official version when it comes out.
