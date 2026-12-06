package ma.translogix.controller.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The sidebar logo of shell.fxml must point to a real PNG, resolved the way FXMLLoader resolves "@" URLs. */
class ShellLogoTest {

    private static final String SHELL = "/ma/translogix/fxml/common/shell.fxml";
    private static final String CHEMIN_RELATIF = "../../images/translogix-logo.png";

    @Test
    void leShellReferenceLeLogo() throws IOException {
        URL shell = getClass().getResource(SHELL);
        assertNotNull(shell);
        try (InputStream in = shell.openStream()) {
            String fxml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(fxml.contains("@" + CHEMIN_RELATIF), "shell.fxml ne référence plus le logo");
        }
    }

    @Test
    void leLogoExisteEtEstUnPng() throws IOException, URISyntaxException {
        URL logo = getClass().getResource(SHELL).toURI().resolve(CHEMIN_RELATIF).toURL();
        try (InputStream in = logo.openStream()) {
            byte[] entete = in.readNBytes(8);
            assertArrayEquals(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}, entete);
        }
    }
}
