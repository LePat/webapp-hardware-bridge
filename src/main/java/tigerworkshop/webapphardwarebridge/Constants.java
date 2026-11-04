package tigerworkshop.webapphardwarebridge;

import java.io.InputStream;
import java.util.Properties;

public class Constants {
    public static final String APP_NAME = "WebApp Hardware Bridge";
    public static final String APP_ID = "tigerworkshop.webapphardwarebridge";
    // Source unique : "version" dans build.gradle, injectee dans version.properties
    // par processResources. "dev" si lance hors Gradle (IDE sans delegation Gradle).
    public static final String VERSION = loadVersion();

    private static String loadVersion() {
        try (InputStream in = Constants.class.getResourceAsStream("version.properties")) {
            if (in != null) {
                Properties props = new Properties();
                props.load(in);
                String v = props.getProperty("version", "").trim();
                if (!v.isEmpty() && !v.startsWith("${")) {
                    return v;
                }
            }
        } catch (Exception ignored) {
            // on retombe sur "dev"
        }
        return "dev";
    }
}
