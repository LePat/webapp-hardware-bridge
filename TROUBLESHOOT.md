# Troubleshoot

- **GUI does not run on Windows?** Install [vc_redist.x64.exe](https://www.microsoft.com/en-US/download/details.aspx?id=48145)
- **"Unable to bind port, another instance is already running?"**: another bridge (or another program)
  already uses the port. Close it, or change [Port](CONFIGURATION.md#port).
- **A serial WebSocket closes right away with code `4001`**: no serial port is selected for that type, or
  the port is unplugged. Select it in the Web UI; the channel opens again once the port is back.
- **WebSocket closed with code `1003` ("Invalid token"), or HTTP `401`**: authentication is enabled and
  the token is missing or wrong (`?token=<token>` on WebSockets, `Authorization: Bearer <token>` on the
  HTTP API).
- **WebSocket closed with code `1008` ("Origin not allowed")**: the page's origin is not in
  [Allowed origins](CONFIGURATION.md#allowed-origins).
- **HTTP `403 Invalid Host header`**: the bridge is reached by a host name that is neither `localhost`,
  an IP address nor [Address](CONFIGURATION.md#address).
- **Print error "No printer found for type ..."** (raw content) **or "No matched printer"**: the type
  sent by the WebApp has no printer selected, or the selected printer is not available. Select a printer
  for that type in the Web UI. Raw (ESC/POS) content never falls back to the default printer.
- **"Binary data not supported on /printer"**: the WebApp sends raw bytes to `/printer`. Send JSON
  `{"type": "<TYPE>", "raw_content": "<base64>"}` there, or send raw bytes to a serial channel
  `/serial/<TYPE>`.
- **WSS connection refused with TLS enabled**: open `https://<address>:<port>` once in the browser and
  accept the self-signed certificate, using the same address (`127.0.0.1` or `localhost`) as the
  WebApp. A certificate generated before 1.0.3 only covers `127.0.0.1`: delete
  `tls/default-cert.pem` and `tls/default-key.pem` and relaunch to get a new one.
- **Logs**: `log/client.log` in the working directory of the application.
