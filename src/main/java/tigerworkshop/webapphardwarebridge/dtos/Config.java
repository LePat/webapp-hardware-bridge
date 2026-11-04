package tigerworkshop.webapphardwarebridge.dtos;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

@Data
@NoArgsConstructor
public class Config {
    private GUI gui = new GUI();
    private Server server = new Server();
    private Downloader downloader = new Downloader();
    private Printer printer = new Printer();
    private Serial serial = new Serial();

    /**
     * Types communs avec TakePOSConnector (module Dolibarr) : ce sont les valeurs par défaut des deux
     * côtés, pour qu'une installation neuve fonctionne sans renommer quoi que ce soit.
     *   - imprimante système  : /printer, type INVOICE
     *   - ports série         : /serial/WEIGH (balance), /serial/DISPLAY (afficheur client),
     *                           /serial/TICKET (imprimante ticket série)
     */
    public static final String PRINTER_TYPE_INVOICE = "INVOICE";
    public static final String SERIAL_TYPE_WEIGH = "WEIGH";
    public static final String SERIAL_TYPE_DISPLAY = "DISPLAY";
    public static final String SERIAL_TYPE_TICKET = "TICKET";

    /**
     * Configuration d'une installation neuve (pas encore de config.json) : mappings préremplis avec
     * les types communs, sans périphérique choisi. Il ne reste qu'à sélectionner l'imprimante et les
     * ports dans l'interface web ; d'ici là, INVOICE part sur l'imprimante par défaut et les canaux
     * série existent (TakePOS les voit « déconnectés » au lieu d'une erreur 404).
     */
    public static Config withDefaultMappings() {
        Config config = new Config();
        config.getPrinter().getMappings().add(new PrinterMapping(PRINTER_TYPE_INVOICE, "", false, true, 0));
        for (String type : new String[]{SERIAL_TYPE_WEIGH, SERIAL_TYPE_DISPLAY, SERIAL_TYPE_TICKET}) {
            SerialMapping mapping = new SerialMapping();
            mapping.setType(type);
            mapping.setName("");
            config.getSerial().getMappings().add(mapping);
        }
        return config;
    }

    public String toJson() throws JsonProcessingException {
        return new ObjectMapper().writeValueAsString(this);
    }

    @Data
    @NoArgsConstructor
    public static class GUI {
        private Notification notification = new Notification();
    }

    @Data
    @NoArgsConstructor
    public static class Notification {
        private boolean enabled = true;
    }

    @Data
    @NoArgsConstructor
    public static class Server {
        private String address = "127.0.0.1";
        private String bind = "127.0.0.1";
        private int port = 12212;
        // Origines (ex. "https://dolibarr.example.com") autorisees a utiliser le WHB depuis un
        // navigateur : CORS et WebSockets. Vide = toute origine (comportement historique). Les
        // modifications (PUT /config.json, restart) exigent toujours l'interface du WHB ou une
        // origine listee ici. Voir AccessGuard.
        private ArrayList<String> allowedOrigins = new ArrayList<>();
        private Authentication authentication = new Authentication();
        private TLS tls = new TLS();

        @JsonIgnore
        public String getUri() {
            return (tls.isEnabled() ? "https://" : "http://") + address + ":" + port;
        }
    }

    @Data
    @NoArgsConstructor
    public static class Authentication {
        private boolean enabled = false;
        private String token = null;
    }

    @Data
    @NoArgsConstructor
    public static class TLS {
        private boolean enabled = false ;
        private boolean selfSigned = true;
        private String cert = "tls/default-cert.pem";
        private String key = "tls/default-key.pem";
        private String caBundle = null;
    }

    @Data
    @NoArgsConstructor
    public static class Downloader {
        private boolean ignoreTLSCertificateError = false;
        private double timeout = 30;
        private String path = "downloads";
    }

    @Data
    @NoArgsConstructor
    public static class Printer {
        private boolean enabled = true;
        private boolean autoAddUnknownType = false;
        // true : sans mapping pour le type demandé (ou mapping sans imprimante choisie), le document
        // part sur l'imprimante par défaut du système plutôt que d'échouer.
        private boolean fallbackToDefault = true;
        private ArrayList<PrinterMapping> mappings = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    public static class Serial {
        private boolean enabled = true;
        private ArrayList<SerialMapping> mappings = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PrinterMapping {
        private String type;
        private String name;

        private boolean autoRotate = false;
        private boolean resetImageableArea = true;
        private int forceDPI = 0;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SerialMapping {
        private String type;
        private String name;

        private Integer baudRate;
        private Integer numDataBits;
        private Integer numStopBits;
        private Integer parity;

        private Boolean readMultipleBytes = false;
        private String readCharset = StandardCharsets.UTF_8.toString();
    }
}