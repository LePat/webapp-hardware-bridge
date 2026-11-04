package tigerworkshop.webapphardwarebridge;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fazecast.jSerialComm.SerialPort;
import io.javalin.Javalin;
import io.javalin.community.ssl.SslPlugin;
import io.javalin.http.ContentType;
import io.javalin.plugin.bundled.CorsPluginConfig;
import io.javalin.util.JavalinBindException;
import io.javalin.websocket.WsContext;
import lombok.extern.log4j.Log4j2;
import tigerworkshop.webapphardwarebridge.dtos.*;
import tigerworkshop.webapphardwarebridge.interfaces.WebSocketServerInterface;
import tigerworkshop.webapphardwarebridge.interfaces.WebSocketServiceInterface;
import tigerworkshop.webapphardwarebridge.responses.PrintDocument;
import tigerworkshop.webapphardwarebridge.services.ConfigService;
import tigerworkshop.webapphardwarebridge.utils.CertificateGenerator;
import tigerworkshop.webapphardwarebridge.utils.EscPOSPrinter;
import tigerworkshop.webapphardwarebridge.utils.ThreadUtil;
import tigerworkshop.webapphardwarebridge.websocketservices.PrinterWebSocketService;
import tigerworkshop.webapphardwarebridge.websocketservices.SerialWebSocketService;

import javax.print.PrintService;
import java.awt.print.PrinterJob;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

@Log4j2
public class Server implements WebSocketServerInterface {
    private Javalin javalinServer;

    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final ConfigService configService = ConfigService.getInstance();

    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<WsContext>> socketChannelSubscriptions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<WebSocketServiceInterface>> serviceChannelSubscriptions = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<WebSocketServiceInterface> services = new ConcurrentLinkedQueue<>();

    public static void main(String[] args) {
        try {
            new Server().start();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    synchronized public void start() throws Exception {
        Config config = configService.getConfig();

        Config.Server serverConfig = config.getServer();

        // Create Javalin Server
        javalinServer = Javalin.create(cfg -> {
            cfg.showJavalinBanner = false;
            cfg.staticFiles.add(staticFiles -> staticFiles.directory = "web");
            cfg.bundledPlugins.enableCors(cors -> cors.addRule(CorsPluginConfig.CorsRule::anyHost));

            if (serverConfig.getTls().isEnabled()) {
                if (serverConfig.getTls().isSelfSigned()) {
                    log.info("TLS Enabled with self-signed certificate");

                    CertificateGenerator.generateSelfSignedCertificate(serverConfig.getAddress(), serverConfig.getTls().getCert(), serverConfig.getTls().getKey());

                    log.info("For first time setup, open in browser and trust the certificate: {}", serverConfig.getUri());
                }

                SslPlugin plugin = new SslPlugin(conf -> {
                    conf.insecure = false;
                    conf.securePort = serverConfig.getPort();
                    conf.pemFromPath(serverConfig.getTls().getCert(), serverConfig.getTls().getKey());
                    conf.sniHostCheck = !serverConfig.getTls().isSelfSigned();
                });
                cfg.registerPlugin(plugin);
            }
        });

        // Add WebSocket Auth
        javalinServer.wsBefore(ctx -> {
            ctx.onConnect(wsConnectContext -> {
                wsConnectContext.session.getPolicy().setMaxBinaryMessageSize(-1);
                wsConnectContext.session.getPolicy().setMaxTextMessageSize(-1);
                wsConnectContext.enableAutomaticPings(5, TimeUnit.SECONDS);
                if (serverConfig.getAuthentication().isEnabled()) {
                    if (Optional.ofNullable(wsConnectContext.queryParam("token")).orElse("").equals(serverConfig.getAuthentication().getToken())) {
                        return;
                    }
                    wsConnectContext.closeSession(1003, "Invalid token");
                }
            });
        });

        // Add WebSocket Printer Service
        Config.Printer printerConfig = config.getPrinter();
        if (printerConfig.isEnabled()) {
            PrinterWebSocketService printerWebSocketService = new PrinterWebSocketService();
            printerWebSocketService.start();

            javalinServer.ws(printerWebSocketService.getChannel(), ws -> {
                ws.onConnect(ctx -> {
                    log.info("{} connected to {}", ctx.host(), printerWebSocketService.getChannel());
                    addSocketToChannel(printerWebSocketService.getChannel(), ctx);
                });

                ws.onClose(ctx -> {
                    log.info("{} disconnected from {}", ctx.host(), printerWebSocketService.getChannel());
                    removeSocketFromChannel(printerWebSocketService.getChannel(), ctx);
                });

                ws.onMessage(ctx -> {
                    log.info("{} sent message to {}: {}", ctx.host(), printerWebSocketService.getChannel(), ctx.message());
                    messageToService(printerWebSocketService.getChannel(), ctx.message());
                });

                // Format non supporte sur ce canal (JSON attendu) : sans ce handler, un message binaire
                // (ex. ticket ESC/POS brut) disparaissait sans aucune trace. Le service le refuse
                // explicitement (log + reponse success=false).
                ws.onBinaryMessage(ctx -> {
                    log.info("{} sent binary message to {}: {} bytes", ctx.host(), printerWebSocketService.getChannel(), ctx.data().length);
                    messageToService(printerWebSocketService.getChannel(), ctx.data());
                });
            });

            registerService(printerWebSocketService);
        }

        // Add WebSocket Serial Service
        Config.Serial serialConfig = config.getSerial();
        if (serialConfig.isEnabled()) {
            serialConfig.getMappings().forEach(mapping -> {
                try {
                    log.info("Starting SerialWebSocketService: {}", mapping.toString());
                    SerialWebSocketService serialWebSocketService = new SerialWebSocketService(mapping);
                    serialWebSocketService.start();
                    registerService(serialWebSocketService);

                    javalinServer.ws(serialWebSocketService.getChannel(), ws -> {
                        ws.onConnect(ctx -> {
                            log.info("{} connected to {}", ctx.host(), serialWebSocketService.getChannel());
                            // Pastille TakePOS représentative : ne garder la WS que si le port
                            // série est réellement ouvert. Sinon on ferme aussitôt (le client passe
                            // à 'déconnecté' et retentera). Le 101 est émis puis fermé proprement,
                            // donc pas de handshake en échec qui saturerait la file d'admission WS.
                            if (serialWebSocketService.isPortOpen()) {
                                addSocketToChannel(serialWebSocketService.getChannel(), ctx);
                            } else {
                                ctx.closeSession(4001, "serial port closed");
                            }
                        });

                        ws.onClose(ctx -> {
                            log.info("{} disconnected from {}", ctx.host(), serialWebSocketService.getChannel());
                            removeSocketFromChannel(serialWebSocketService.getChannel(), ctx);
                        });

                        ws.onMessage(ctx -> {
                            log.info("{} sent message to {}: {}", ctx.host(), serialWebSocketService.getChannel(), ctx.message());
                            messageToService(serialWebSocketService.getChannel(), ctx.message());
                        });

                        ws.onBinaryMessage(ctx -> {
                            log.info("{} sent binary message to {}: {}", ctx.host(), serialWebSocketService.getChannel(), ctx.data());
                            messageToService(serialWebSocketService.getChannel(), ctx.data());
                        });
                    });
                } catch (Exception e) {
                    String message = "Failed to start SerialWebSocketService for " + mapping.getType() + ": " + e.getMessage();
                    log.error(message);
                    try {
                        messageToService("/notification", objectMapper.writeValueAsString(new NotificationDTO("ERROR", "Serial", message)));
                    } catch (JsonProcessingException ex) {
                        log.error("Failed to send notification: {}", ex.getMessage());
                    }
                }
            });
        }
        
        // Add TakePOS WebSocket Service
        String channelTakePOS = "takepos";
        String channelBalance = "balance";
        
        javalinServer.ws(channelTakePOS, ws -> {
            ws.onConnect(ctx -> {
                log.info("{} connected to {}", ctx.host(), channelTakePOS);
                addSocketToChannel(channelTakePOS, ctx);
            });

            ws.onClose(ctx -> {
                log.info("{} disconnected from {}", ctx.host(), channelTakePOS);
                removeSocketFromChannel(channelTakePOS, ctx);
            });

            ws.onMessage(ctx -> {
                log.info("{} sent message to {}: {}", ctx.host(), channelTakePOS, ctx.message());
                if (getSocketsForChannel(channelBalance).size() > 0) {
                	getSocketsForChannel(channelBalance).forEach(client -> client.send(ctx.message()));
                } else {
                	throw new Exception("No channelBalance available");
                }
            });

            ws.onBinaryMessage(ctx -> {
                log.info("{} sent binary message to {}: {}", ctx.host(), channelTakePOS, ctx.data());
                if (getSocketsForChannel(channelBalance).size() > 0) {
	                getSocketsForChannel(channelBalance).forEach(client -> client.send(ctx.data()));
	            } else {
	            	throw new Exception("No channelBalance available");
	            }
            });
            
            ws.onError(ctx -> {
            	log.info("{} sent error to {}: {}", ctx.host(), channelTakePOS, ctx.error());
                getSocketsForChannel(channelTakePOS).forEach(client -> client.send(ctx.error()));
            });
        });
        
        // Add Balance WebSocket Service
        javalinServer.ws(channelBalance, ws -> {
            ws.onConnect(ctx -> {
                log.info("{} connected to {}", ctx.host(), channelBalance);
                addSocketToChannel(channelBalance, ctx);
            });

            ws.onClose(ctx -> {
                log.info("{} disconnected from {}", ctx.host(), channelBalance);
                removeSocketFromChannel(channelBalance, ctx);
            });

            ws.onMessage(ctx -> {
                log.info("{} sent message to {}: {}", ctx.host(), channelBalance, ctx.message());
                getSocketsForChannel(channelTakePOS).forEach(client -> client.send(ctx.message()));
            });

            ws.onBinaryMessage(ctx -> {
                log.info("{} sent binary message to {}: {}", ctx.host(), channelBalance, ctx.data());
                getSocketsForChannel(channelTakePOS).forEach(client -> client.send(ctx.data()));
            });
        });
        
        // Add POSPrinter Service
        String channelPOSPrinter = "posprinter";
        
        javalinServer.ws(channelPOSPrinter, ws -> {
            ws.onConnect(ctx -> {
                log.info("{} connected to {}", ctx.host(), channelPOSPrinter);
                addSocketToChannel(channelPOSPrinter, ctx);
            });

            ws.onClose(ctx -> {
                log.info("{} disconnected from {}", ctx.host(), channelPOSPrinter);
                removeSocketFromChannel(channelPOSPrinter, ctx);
            });

            ws.onMessage(ctx -> {
                log.info("{} sent message to {}: {}", ctx.host(), channelPOSPrinter, ctx.message());
                PrintDocument printDocument = objectMapper.readValue(ctx.message(), PrintDocument.class);
                EscPOSPrinter.convertReceiptToHTMLAndSendResult(printDocument.getRawContent().getBytes(), true, getSocketsForChannel(channelPOSPrinter), channelPOSPrinter);
            });

            ws.onBinaryMessage(ctx -> {
                log.info("{} sent binary message to {}: {}", ctx.host(), channelPOSPrinter, ctx.data());
                EscPOSPrinter.convertReceiptToHTMLAndSendResult(ctx.data(), false, getSocketsForChannel(channelPOSPrinter), channelPOSPrinter);
            });
        });
        
        // Add Console WebSocket Service
        String channelConsole = "console";
        javalinServer.ws(channelConsole, ws -> {
            ws.onConnect(ctx -> {
                log.info("{} connected to {}", ctx.host(), channelConsole);
                addSocketToChannel(channelConsole, ctx);
            });

            ws.onClose(ctx -> {
                log.info("{} disconnected from {}", ctx.host(), channelConsole);
                removeSocketFromChannel(channelConsole, ctx);
            });

            ws.onMessage(ctx -> {
                log.info("{} sent message to {}: {}", ctx.host(), channelConsole, ctx.message());
                getSocketsForChannel(channelConsole).forEach(client -> client.send(ctx.message()));
            });

            ws.onBinaryMessage(ctx -> {
                log.info("{} sent binary message to {}: {}", ctx.host(), channelConsole, ctx.data());
                getSocketsForChannel(channelConsole).forEach(client -> client.send(ctx.data()));
            });
        });

        // Add HTTP Auth
        javalinServer.before(ctx -> {
            if (serverConfig.getAuthentication().isEnabled()) {
                try {
                    // Bearer Token
                    if (Optional.ofNullable(ctx.header("Authorization")).orElse("").endsWith(serverConfig.getAuthentication().getToken())) {
                        return;
                    }

                    // Basic Auth
                    if (ctx.basicAuthCredentials() != null && Objects.equals(ctx.basicAuthCredentials().getPassword(), serverConfig.getAuthentication().getToken())) {
                        return;
                    }
                } catch (Exception e) {
                    // NOOP
                }

                ctx.header("WWW-Authenticate", "Basic realm=\"Token required\"");
                ctx.res().sendError(401, "Token mismatch");
            }
        });

        // Add HTTP Service
        javalinServer.get("/config.json", ctx -> {
            ctx.contentType(ContentType.APPLICATION_JSON).result(configService.getConfig().toJson());
        });

        javalinServer.put("/config.json", ctx -> {
            configService.loadFromJson(ctx.body());
            configService.save();

            messageToService("/notification", objectMapper.writeValueAsString(new NotificationDTO("INFO", "Setting", "Setting saved successfully")));

            ctx.contentType(ContentType.APPLICATION_JSON).result(configService.getConfig().toJson());
        });

        javalinServer.get("/system/printers.json", ctx -> {
            ArrayList<PrintServiceDTO> dtos = new ArrayList<>();
            for (PrintService service : PrinterJob.lookupPrintServices()) {
                dtos.add(new PrintServiceDTO(service.getName(), ""));
            }

            ctx.contentType(ContentType.APPLICATION_JSON).result(objectMapper.writeValueAsString(dtos));
        });

        javalinServer.get("/system/serials.json", ctx -> {
            ArrayList<SerialPortDTO> dtos = new ArrayList<>();
            for (SerialPort port : SerialPort.getCommPorts()) {
            	boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
                dtos.add(new SerialPortDTO(isWindows ? port.getSystemPortName() : port.getSystemPortPath(), port.getPortDescription(), port.getManufacturer()));
            }

            ctx.contentType(ContentType.APPLICATION_JSON).result(objectMapper.writeValueAsString(dtos));
        });

        javalinServer.get("/system/version.json", ctx -> {
            VersionDTO dto = new VersionDTO(Constants.APP_NAME, Constants.APP_ID, Constants.VERSION);

            ctx.contentType(ContentType.APPLICATION_JSON).result(objectMapper.writeValueAsString(dto));
        });

        javalinServer.post("/system/restart.json", ctx -> {
            stop();
            ThreadUtil.silentSleep(500);
            start();

            messageToService("/notification", objectMapper.writeValueAsString(new NotificationDTO("INFO", "Restart", "Server restarted successfully")));
        });

        try {
            javalinServer.start(serverConfig.getBind(), serverConfig.getPort());
            log.info("{} {} running on {}", Constants.APP_NAME, Constants.VERSION, serverConfig.getUri());
        } catch (JavalinBindException e) {
            log.info("Unable to bind port, another instance is already running?");
            System.exit(1);
        }
    }

    synchronized public void stop() throws Exception {
        for (Iterator<WebSocketServiceInterface> it = services.iterator(); it.hasNext(); ) {
            WebSocketServiceInterface service = it.next();
            unregisterService(service);
            service.stop();
            it.remove();
        }
        javalinServer.stop();
    }

    /*
     * Service to Server listener
     */
    @Override
    public void messageToServer(String channel, String message) {
        log.debug("Received data from channel: {}, Data: {}", channel, message);
        ConcurrentLinkedQueue<WsContext> connectionList = socketChannelSubscriptions.getOrDefault(channel, new ConcurrentLinkedQueue<>());
        for (Iterator<WsContext> it = connectionList.iterator(); it.hasNext(); ) {
            try {
                WsContext conn = it.next();
                conn.send(message);
            } catch (Exception e) {
                log.warn("Exception {}: {}, removing connection from list", e.getClass().getSimpleName(), e.getMessage());
                it.remove();
            }
        }
    }

    @Override
    public void messageToServer(String channel, byte[] message) {
        log.debug("Received data from channel: {}, Data: {}", channel, message);
        ConcurrentLinkedQueue<WsContext> connectionList = socketChannelSubscriptions.getOrDefault(channel, new ConcurrentLinkedQueue<>());
        for (Iterator<WsContext> it = connectionList.iterator(); it.hasNext(); ) {
            WsContext conn = it.next();
            try {
                conn.send(ByteBuffer.wrap(message));
            } catch (Exception e) {
                log.warn("Exception: Removing connection from list");
                it.remove();
            }
        }
    }

    /*
     * Service to Service listener
     */
    @Override
    public void messageToService(String channel, String message) {
        ConcurrentLinkedQueue<WebSocketServiceInterface> services = getServicesForChannel(channel);
        for (WebSocketServiceInterface service : services) {
            log.info("Sending message: {} to channel: {}, service = {}", message, channel, service.getClass().getSimpleName());
            service.messageToService(message);
        }
    }

    @Override
    public void messageToService(String channel, byte[] bytes) {
        ConcurrentLinkedQueue<WebSocketServiceInterface> services = getServicesForChannel(channel);
        for (WebSocketServiceInterface service : services) {
            log.info("Sending bytes: {} to channel: {}, service = {}", bytes, channel, service.getClass().getSimpleName());
            service.messageToService(bytes);
        }
    }

    @Override
    public void registerService(WebSocketServiceInterface service) {
        service.onRegister(this);
        addServiceToChannel(service.getChannel(), service);
    }

    @Override
    public void unregisterService(WebSocketServiceInterface service) {
        service.onUnregister();
        removeServiceFromChannel(service.getChannel(), service);
    }

    /*
     * Socket to Channel operations
     */
    private ConcurrentLinkedQueue<WsContext> getSocketsForChannel(String channel) {
        return socketChannelSubscriptions.getOrDefault(channel, new ConcurrentLinkedQueue<>());
    }

    void addSocketToChannel(String channel, WsContext socket) {
        ConcurrentLinkedQueue<WsContext> connectionList = getSocketsForChannel(channel);
        connectionList.add(socket);
        socketChannelSubscriptions.put(channel, connectionList);
    }

    private void removeSocketFromChannel(String channel, WsContext socket) {
        ConcurrentLinkedQueue<WsContext> connectionList = getSocketsForChannel(channel);
        connectionList.remove(socket);
        socketChannelSubscriptions.put(channel, connectionList);
    }

    @Override
    public void disconnectChannel(String channel, int code, String reason) {
        ConcurrentLinkedQueue<WsContext> connectionList = getSocketsForChannel(channel);
        for (Iterator<WsContext> it = connectionList.iterator(); it.hasNext(); ) {
            WsContext conn = it.next();
            try {
                conn.closeSession(code, reason);
            } catch (Exception e) {
                log.warn("Failed to close session on {}: {}", channel, e.getMessage());
            }
            it.remove();
        }
    }

    /*
     * Service to Channel operations
     */
    private ConcurrentLinkedQueue<WebSocketServiceInterface> getServicesForChannel(String channel) {
        ConcurrentLinkedQueue<WebSocketServiceInterface> services = new ConcurrentLinkedQueue<>();
        services.addAll(serviceChannelSubscriptions.getOrDefault(channel, new ConcurrentLinkedQueue<>()));
        services.addAll(serviceChannelSubscriptions.getOrDefault("*", new ConcurrentLinkedQueue<>()));
        return services;
    }

    private void addServiceToChannel(String channel, WebSocketServiceInterface service) {
        ConcurrentLinkedQueue<WebSocketServiceInterface> serviceList = serviceChannelSubscriptions.getOrDefault(channel, new ConcurrentLinkedQueue<>());
        serviceList.add(service);
        serviceChannelSubscriptions.put(channel, serviceList);
        if (!services.contains(service)) {
            services.add(service);
        }
    }

    private void removeServiceFromChannel(String channel, WebSocketServiceInterface service) {
        ConcurrentLinkedQueue<WebSocketServiceInterface> serviceList = getServicesForChannel(channel);
        serviceList.remove(service);
        serviceChannelSubscriptions.put(channel, serviceList);
        services.remove(service);
    }
}
