# Resource pack

The pack has the look of the book and the pictures of all your books. The plugin builds it at start and on each `/bookui reload`. Without it, players see empty squares.

## How to send it

Set `resource-pack.mode` in `config.yml`:

| Mode | What happens |
|---|---|
| `none` | The plugin sends nothing. Give the players `plugins/BookUI/bookui-pack-<theme>.zip` yourself |
| `self-host` | The plugin serves the file from your server. You need one open port |
| `url` | Players download it from an address where you upload the file |

### self-host

```yaml
resource-pack:
  mode: self-host
  self-host:
    bind: 0.0.0.0
    port: 8765
    public-address: play.example.com
```

`public-address` is the address players use to join, without the port. Open the port 8765 (TCP) in your firewall or in the panel of your host.

### url

```yaml
resource-pack:
  mode: url
  url: "https://example.com/bookui-pack.zip"
```

The address must download the file directly, not open a page. When the books change, the pack changes: upload it again.

## Other options

| Option | What it does |
|---|---|
| `sha1` | SHA-1 of the file at `url`. Empty: the one of the pack made by the plugin |
| `required` | Players who refuse the pack are disconnected |
| `send-on-join` | Sends it when a player joins |
| `extract-bundled` | `false` lets you edit the files in `plugins/BookUI/base/` |

## Look of the book

`resource-pack.theme` has four values: `template-1` (worn parchment), `template-2` (the book of the game), `template-3` (red leather and ribbon) and `template-4` (brown leather with gold corners).

![template-3 and template-4](../images/templates.png)

Minecraft uses one look for every book on the server.
