# Changelogs

Versions 1.0.2 and later are released by the [LePat fork](https://github.com/LePat/webapp-hardware-bridge);
the original [imTigger](https://github.com/imTigger/webapp-hardware-bridge) project stopped at 1.0.1.

## 1.0.3

### Security
- HTTP authentication could be bypassed: a request without token was answered 401 but still processed
  (a `PUT /config.json` without token saved the configuration), a token was accepted with any prefix
  (`Bearer anything<token>`), and an empty token with authentication enabled accepted everything. The
  token is now compared exactly (constant time), and an empty token refuses everything.
- `Host` header checked: only `localhost`, IP addresses and `server.address`/`server.bind` are accepted,
  against DNS rebinding.
- Settings changes and restart (`PUT /config.json`, `POST /system/restart.json`) only from the bridge's
  own Web UI, a non-browser client or an allowed origin: any website open in the browser could rewrite
  the configuration.
- `GET /config.json` from another website no longer returns the authentication token.
- New `server.allowedOrigins` setting: when set, only these websites can open WebSockets and read the
  HTTP API.
- With TLS enabled, the server listened on every network interface (`0.0.0.0`) whatever `server.bind`;
  it now listens on `server.bind` only.

### Printing
- Raw content (`raw_content`, e.g. ESC/POS) is no longer sent to the system default printer when its
  type has no printer, or its printer is missing: it printed pages of garbage on an office printer while
  the WebApp believed the receipt printed. It is now rejected with a print error. Images and PDF keep
  the fallback.
- `raw_content` that is not base64 is rejected: invalid characters were silently skipped, so an HTML
  page sent by mistake (login page after a session expired) was printed as garbage.
- Binary WebSocket messages on `/printer` are rejected with an explicit error (notification and
  `PrintResult`) instead of being lost without a trace.

### Other
- The self-signed certificate generated for a local bridge covers both `127.0.0.1` and `localhost`.
- A fresh `config.json` declares the types used by default by the TakePOSConnector Dolibarr module
  (`INVOICE`, `WEIGH`, `DISPLAY`, `TICKET`), see [Configurations](CONFIGURATION.md#default-mappings-fresh-install).
- Version read from `build.gradle` instead of being hard-coded.
- 32-bit Linux AppImage (`i686`) for old tills, next to the `x86_64` one, see [BUILD.md](BUILD.md).
- Building the AppImage a second time no longer fails with "Permission denied" on the JRE files.

## 1.0.2

- Linux packaging (AppImage) and release pipeline for Windows and Linux.
- Linux tray icon through dorkbox SystemTray (native AppIndicator/GtkStatusIcon), with a correctly sized
  and placed menu.
- Serial ports: resolved when plugged in instead of only at startup, non-blocking loops and no write
  accumulation while a port is closed, WebSocket closed (code `4001`) while its port is down so the
  WebApp shows the device as disconnected.
- Test console for point-of-sale setups (`demo/whb-console.html`, see [demo pages](doc/README.md)):
  virtual customer display, scale (Checkout-Dialog), ESC/POS receipt printer rendered as HTML
  (`/posprinter`), WebSocket console; WSS and token support.
- Documentation fixes (broken links, outdated defaults).

## 1.0.1

- Fixed the 64 KB limit of base64 content.
- Fixed the SNI error with a self-signed certificate for a domain name, and the broken URL displayed
  with a self-signed certificate.
- Version displayed at startup, new `/system/version.json` API.

## From 0.x to 1.0.0

- 1.0 is a major rewrite, while maintain compatibility with existing WebApps
- Settings will lost after upgrade, please reconfigure via "Web UI" or "Web API"

### Feature changes
- Added per printer settings (Auto-rotate, DPI...)
- Added per serial port settings (Baud-rate, data bits, stop bit, parity bit, charset. binary mode, multi-bytes mode)
- Added "Web UI" for configuration, replacing "Configurator"
- Added "Web API", a HTTP API for WebApp to configure directly without using "Web UI" or "Configurator"
- Config file renamed from "setting.json" to "config.json", which is in different format

### Internal changes
- Removed "Configurator"
- Removed undocumented feature "Cloud Proxy"
- Removed usage of JavaFX
- Rewrite config code
- Implementation of WebSocket changed from "Java-WebSocket" to "Javalin"
- Internal dataflow optimization
- Simplified code by using "Lombok"
- Upgrade Java version from 8 to 21
- Many dependencies upgrades and security fixes
