package org.endeavourhealth.sftpreader;

import org.junit.jupiter.api.Test;

import java.net.URL;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Two BouncyCastle versions in WEB-INF/lib broke PGP decryption: Tomcat loaded the classes of the old one
 * (keycloak-common's jdk15on 1.60). Each BouncyCastle class must come from one jar only.
 */
public class BouncyCastleClasspathTest {

    @Test
    public void bouncyCastleClassesAreOnTheClasspathOnce() throws Exception {
        for (String name : new String[] {"org/bouncycastle/util/BigIntegers.class",
                                         "org/bouncycastle/jce/provider/BouncyCastleProvider.class"}) {
            List<URL> found = Collections.list(getClass().getClassLoader().getResources(name));
            assertEquals(1, found.size(), name + " found in " + found);
        }
    }
}
