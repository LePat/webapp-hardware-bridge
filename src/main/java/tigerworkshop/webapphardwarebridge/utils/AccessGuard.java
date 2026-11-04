package tigerworkshop.webapphardwarebridge.utils;

import tigerworkshop.webapphardwarebridge.dtos.Config;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Regles d'acces au serveur HTTP/WebSocket du WHB.
 * <p>
 * Le WHB ecoute sur la machine de caisse et pilote du materiel (imprimante, tiroir, balance...).
 * N'importe quelle page web ouverte dans le navigateur de la caisse peut lui envoyer des requetes :
 * <ul>
 *   <li><b>Host</b> : seuls localhost, l'adresse configuree et les IP litterales sont acceptes.
 *   Bloque le DNS rebinding (un domaine malveillant qui se resout en 127.0.0.1 et devient ainsi
 *   « meme origine » que le WHB, ce qui contournerait les controles d'Origin ci-dessous).</li>
 *   <li><b>Origine propre</b> : l'interface web du WHB lui-meme (meme hote autorise, meme port),
 *   ou pas d'en-tete Origin (client non navigateur : curl, script local, GET meme origine).</li>
 *   <li><b>Origines autorisees</b> ({@code server.allowedOrigins}) : liste vide = toute origine
 *   pour le CORS et les WebSockets (comportement historique) ; liste renseignee = seulement elles.
 *   Les operations qui modifient le WHB (PUT config, restart) exigent toujours une origine propre
 *   ou explicitement listee.</li>
 * </ul>
 */
public class AccessGuard {
    private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private final Config.Server serverConfig;

    public AccessGuard(Config.Server serverConfig) {
        this.serverConfig = serverConfig;
    }

    /**
     * Host header (avec ou sans port) acceptable : localhost, IP litterale, adresse ou bind configures.
     */
    public boolean isAllowedHost(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            // HTTP/1.0 sans Host : pas un navigateur, rien a rebinder.
            return true;
        }
        return isAllowedHostName(stripPort(hostHeader.trim()));
    }

    /**
     * Origin qui designe le WHB lui-meme (son interface web).
     */
    public boolean isOwnOrigin(String origin) {
        if (origin == null) {
            return true;
        }
        try {
            URI uri = new URI(origin.trim());
            if (uri.getHost() == null) {
                return false; // "null" (file://, iframe sandbox...) n'est pas le WHB
            }
            int port = uri.getPort() != -1 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
            return port == serverConfig.getPort() && isAllowedHostName(uri.getHost());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Origin explicitement listee dans server.allowedOrigins.
     */
    public boolean isListedOrigin(String origin) {
        if (origin == null) {
            return false;
        }
        String normalized = normalizeOrigin(origin);
        List<String> allowed = serverConfig.getAllowedOrigins();
        return allowed != null && allowed.stream().anyMatch(o -> normalizeOrigin(o).equals(normalized));
    }

    /**
     * Ouverture d'un WebSocket / lecture via CORS : origine propre, listee, ou toute origine si la
     * liste est vide.
     */
    public boolean isOriginAllowedToUse(String origin) {
        return isOwnOrigin(origin) || isAllowAnyOrigin() || isListedOrigin(origin);
    }

    /**
     * Modification du WHB (PUT /config.json, POST /system/restart.json) : jamais « toute origine ».
     */
    public boolean isOriginAllowedToChange(String origin) {
        return isOwnOrigin(origin) || isListedOrigin(origin);
    }

    public boolean isAllowAnyOrigin() {
        List<String> allowed = serverConfig.getAllowedOrigins();
        return allowed == null || allowed.isEmpty();
    }

    /**
     * Comparaison de secrets en temps constant (null = different).
     */
    public static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return java.security.MessageDigest.isEqual(a.getBytes(java.nio.charset.StandardCharsets.UTF_8), b.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    public static String normalizeOrigin(String origin) {
        String o = origin.trim().toLowerCase(Locale.ROOT);
        while (o.endsWith("/")) {
            o = o.substring(0, o.length() - 1);
        }
        return o;
    }

    private boolean isAllowedHostName(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        if (h.startsWith("[") && h.endsWith("]")) {
            return true; // IPv6 litterale
        }
        if (h.equals("localhost") || IPV4.matcher(h).matches() || h.contains(":")) {
            return true;
        }
        return h.equalsIgnoreCase(nullToEmpty(serverConfig.getAddress())) || h.equalsIgnoreCase(nullToEmpty(serverConfig.getBind()));
    }

    private static String stripPort(String hostHeader) {
        if (hostHeader.startsWith("[")) {
            int end = hostHeader.indexOf(']');
            return end > 0 ? hostHeader.substring(0, end + 1) : hostHeader;
        }
        int colon = hostHeader.lastIndexOf(':');
        return colon > 0 && hostHeader.indexOf(':') == colon ? hostHeader.substring(0, colon) : hostHeader;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
