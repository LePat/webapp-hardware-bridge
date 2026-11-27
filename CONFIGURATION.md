# Configurations

## Web/WebSocket Server

### Bind

Address the server listens on.

- (Default) `127.0.0.1` 
- `127.0.0.1` for normal usage: the browser runs on the same computer as the bridge
- The address of a network interface (e.g. `192.168.1.10`) to share the bridge's devices with other
  computers or tablets of the local network (shared receipt printer, kitchen printer...)
- `0.0.0.0` listens on every interface (Not recommended)

When the bridge is reachable from the network, any device of that network can print, open the cash
drawer or read the scale unless protected:

- enable [authentication](ADVANCED.md#authentication) and give the token to the WebApp;
- set [Allowed origins](#allowed-origins) to the address of the WebApp;
- set [Address](#address) to the same network address, so that the generated self-signed certificate
  covers it, and [enable TLS](#enable-tls): a page served over HTTPS may connect to `ws://127.0.0.1`,
  but browsers block `ws://` to another address (mixed content). Accept the certificate once in the
  browser of each device (`https://<address>:12212`).

### Address

Address used to reach the bridge: shown in the URLs it displays, accepted in the `Host` header, and
written in the generated self-signed certificate.

- (Default) `127.0.0.1` 
- `127.0.0.1` unless you need to allow internal/internet access
- IP address / Domain name accepted

### Port

- (Default) `12212`
- Range: `1024` - `65535`

### Allowed origins

Websites (origins, e.g. `https://dolibarr.example.com`) allowed to use the bridge from a browser.
See [Security](ADVANCED.md#security).

- (Default) Empty: any website can use the WebSockets and read the HTTP API (former behavior),
  but only the bridge's own Web UI can change the settings or restart it
- One origin per line: only these websites (and the Web UI) can open WebSockets, read the HTTP API
  through CORS, and change the settings

### Enable authentication

[See Authentication for more detail](ADVANCED.md#authentication)

- (Default) `false`

#### Token

- (Default) Blank
- Accept any text value

### Enable TLS

[See HTTPS/WSS Support for more detail](ADVANCED.md#httpswss-support)

- (Default) `false`

#### Self Signed

- (Default) `true`

#### Cert

- (Default) `tls/default-cert.pem`

#### Key

- (Default) `tls/default-key.pem`

#### CA Bundle

- (Default) Empty

## Downloader

### Path

Directory to save downloaded files

- (Default) `downloads`

### Timeout

Seconds before download timeout

- (Default) `30`

### Ignore TLS certificate error

Ignore any TLS certificate error (self-signed, expired...) when downloading files

Not recommended for normal usage, useful in some corporate networks where firewall doing MITM

- (Default) `false`

## Default mappings (fresh install)

When no `config.json` exists yet, WHB creates one with mappings for the types used by default by
TakePOSConnector (Dolibarr module), so both sides agree without renaming anything. Only the device
has to be selected in the Web UI:

| Type | WebSocket | Device |
|---|---|---|
| `INVOICE` | `/printer` (JSON `{type, raw_content}`) | system printer; until one is selected, the default printer |
| `WEIGH` | `/serial/WEIGH` | weighing scale |
| `DISPLAY` | `/serial/DISPLAY` | customer display |
| `TICKET` | `/serial/TICKET` (raw ESC/POS bytes) | serial receipt printer |

A serial mapping without a port keeps its channel closed (WebSocket close code `4001`), so the WebApp
shows the device as disconnected instead of getting a 404.

## Printers

### Enabled

- (Default) `true`

### Auto add unknown type

Auto add type mapping to configuration when document received with unknown type

- (Default) `false`

### Fallback to default printer if none matched

Fallback to default printer if none of the printers matched in configuration
(also used when a mapping exists but no printer has been selected for it yet, or when the
selected printer is not available).

Only images and PDF fall back to the default printer: raw content (`raw_content`, e.g. ESC/POS
for a receipt printer) is printer-specific, so it is rejected with a print error instead.

- (Default) `true`

#### Type

Mapping key between WebApp and physically printer name in operating system

#### Printer Name

Printer name in operating system

#### Auto Rotate

Auto rotate portrait / landscape

- (Default) `false`

#### Reset imageable area

Required by some printer to handle size correctly

- (Default) `true`

#### Force DPI

Required by some printer/operating system to handle DPI correctly

- (Default) `0` 
-  `0` - Auto detect
- Common values: `213`, `300`

## Serials

### Enabled

- (Default) `true`

#### Type

Mapping key between WebApp and physically serial port name in operating system

#### Serial Port

Serial port name in operating system

#### Baud Rate

Auto-detect when leave blank

- (Default) Blank

#### Data Bits

Auto-detect when leave blank

- (Default) Blank

#### Stop Bits

Auto-detect when leave blank

- (Default) Blank

#### Parity

Auto-detect when leave blank

- (Default) Blank

#### Read Charset

Charset to decode data received from serial port

Changing this may break compatibility with WebApp integrated with pre-1.0 version

- (Default) `UTF-8`
- `UTF-8` - Data will be sent to WebSocket as UTF-8 `string`
- `US-ASCII` - Data will be sent to WebSocket as ASCII `string`
- `BINARY` - Data will be sent to WebSocket as `blob`

#### Read Multi-bytes

Read all available bytes in serial port and send them to WebSocket at once

Changing this may break compatibility with WebApp integrated with pre-1.0 version

- (Default) `false`