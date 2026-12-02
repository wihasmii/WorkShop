package com.workshop.sync;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnapshotCryptoTest {

    @Test
    void roundTripAndRejectsWrongPassphrase() throws Exception {
        byte[] plain = "hello-workshop".getBytes(StandardCharsets.UTF_8);
        char[] pass = "correct-horse".toCharArray();
        byte[] blob = SnapshotCrypto.encrypt(plain, pass);
        assertArrayEquals(plain, SnapshotCrypto.decrypt(blob, pass));

        char[] wrong = "wrong-passphrase".toCharArray();
        SyncException ex =
                assertThrows(SyncException.class, () -> SnapshotCrypto.decrypt(blob, wrong));
        assertTrue(ex.getMessage().toLowerCase().contains("passphrase")
                || ex.getMessage().toLowerCase().contains("corrupt"));
        Arrays.fill(pass, '\0');
        Arrays.fill(wrong, '\0');
    }
}
