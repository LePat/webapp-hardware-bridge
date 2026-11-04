# HTTP APIs

CORS allows requests from any origin, unless `server.allowedOrigins` is set (then only these origins).

Access rules (see [Security](ADVANCED.md#security)):

- requests whose `Host` header is neither `localhost`, an IP address, nor the configured `server.address`/`server.bind`
  are refused (`403`, protection against DNS rebinding);
- `PUT /config.json` and `POST /system/restart.json` are only accepted from the bridge's own Web UI, from a client
  sending no `Origin` header (curl, local script), or from an origin listed in `server.allowedOrigins` (`403` otherwise);
- `GET /config.json` from another website returns the configuration **without** the authentication token;
- when authentication is enabled, every request needs the token (`401` otherwise).

You can get the current configuration in your WebApp by using the `/config.json` endpoint, and update it
once your WebApp's origin is listed in `server.allowedOrigins`.

## GET /config.json

Get content of `config.json` file.

## PUT /config.json

Update content of `config.json` file.

## GET /system/printers.json

Return list of available printers.

## GET /system/serials.json

Return list of available serial ports.

## GET /system/version.json

Return application name, id and version.

## POST /system/restart.json

Restart WebSocket/Web server