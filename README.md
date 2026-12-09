# WebApp Hardware Bridge

## Introduction

WebApp Hardware Bridge made it possible for WebApps to perform silent print and access to serial ports.

Common use cases:
- Web-based POS - PDF and ESC/POS receipt silent print
- Web-based WMS - Serial weight scale real-time reading, delivery note/packing List silent print
- Any WebApps need to read/write to serial ports

## About this fork

This is the maintained fork of [imTigger/webapp-hardware-bridge](https://github.com/imTigger/webapp-hardware-bridge),
whose last release is 1.0.1. It is used by the [TakePOSConnector](https://github.com/LePat/takeposconnector)
module of Dolibarr TakePOS, and stays compatible with any WebApp using the original bridge. Main changes
(details in the [Changelogs](CHANGELOG.md)):

- **Security**: authentication bypasses fixed, `Host` and `Origin` checks, allowed origins, token never
  shown to other websites, TLS mode listening on `server.bind` only.
- **Receipt printing**: raw (ESC/POS) content never sent to the system default printer nor printed when
  it is not base64, explicit print errors.
- **Serial ports**: hot-plug, closed channel (code `4001`) while a port is down.
- **Linux**: AppImage, native tray icon.
- **Point-of-sale test console** ([demo pages](doc/README.md)): virtual customer display, scale and
  ESC/POS receipt printer.
- A fresh configuration declares the types used by TakePOSConnector.

## Features

- [x] Direct print from WebApps
- [x] Serial port read/write from WebApps
- [x] Support all modern browsers that implemented WebSocket (Chrome, Firefox, Edge... etc)
- [x] [HTTP API](HTTP_API.md) to configure directly from your WebApp
- [x] [JS SDK/Example included](demo)

### Direct Print
- 0-click silent printing in web browsers
- Download via URL / Base64 encoded file / Base64 encoded binary raw command
- Support multiple printers, mapped by key
- Support PDF/PNG/JPG Printing
- Support RAW/ESC-POS Printing
- Support adding annotation text to PDF/Image before printing
- Per printer settings

### Serial Access
- Bidirectional communication
- Support multiple ports, mapped by key
- Support multiple connection share same serial port
- Serial weigh scale (AWH-SA30 supported out-of-box in JS SDK)
- Per port settings (Baud rate, data bits, stop bit, parity bit, read charset, multi-bytes reads)

### Security
- Optional token authentication, allowed origins, `Host` and `Origin` checks: see
  [Security](ADVANCED.md#security)
- Optional HTTPS/WSS with a generated self-signed certificate

## Download

- **Windows**: `whb.exe` installer (bundled JRE, no separate Java install needed)
- **Linux**: `WebApp_Hardware_Bridge-*-x86_64.AppImage`, or `-i686.AppImage` for 32-bit systems
  (bundled JRE, portable, no install needed). Put it in its own folder: `config.json` and `log/`
  are created next to it. The user needs access to the serial ports (`dialout` group on
  Debian/Ubuntu). Without FUSE, start it with `--appimage-extract-and-run`.

Both are built automatically from tagged releases - see the
[Releases](../../releases) page. Building them yourself is documented in
[BUILD.md](BUILD.md).

## How to use?

### Client Side

1. Install and setup mapping via Web UI / API

2. Start "WebApp Hardware Bridge" and start using your WebApp

### WebApp Side

1. Check [JS SDK/Example](demo)

## How it works?

WebApp Hardware Bridge is a Java based application, which have more access to underlying hardwares.

It exposes a WebSocket server on localhost (or on the address set in `server.bind`) to accept print jobs
and serial connections from browsers.

### Print Jobs 

- PDF/Images job are downloaded/decoded and then sent to mapped printer.
- Raw job are sent to mapped printer directly.

### Serial Connections

- Serial port are opened by Java and "proxied" as WebSocket stream
- Serial port can be shared by multiple connections
- Bidirectional communications possible

### Mappings

Web UI / API are provided to set up mappings between keys and printers/serials.

Therefore, WebApps do not need to care about the actual printer names.

## More documents

- [Configurations](CONFIGURATION.md)
- [HTTP APIs](HTTP_API.md)
- [Advanced Configurations - Authentication](ADVANCED.md#authentication)
- [Advanced Configurations - HTTPS/WSS Support](ADVANCED.md#httpswss-support)
- [Build from source](BUILD.md)
- [Code signing (Windows)](doc/CODE_SIGNING.md)
- [Troubleshooting](TROUBLESHOOT.md)

## Upgrade

- Settings will lost after upgrade from 0.x to 1.0, please reconfigure via "Web UI" or "Web API"

## Changelogs

- [Changelogs](CHANGELOG.md)
