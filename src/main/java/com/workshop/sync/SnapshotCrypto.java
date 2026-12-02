package com.workshop.sync;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Passphrase → PBKDF2-HMAC-SHA256 KEK → wrap random DEK → AES-GCM payload.
 * The passphrase never leaves the device; only ciphertext is written to the sync folder.
 */
public final class SnapshotCrypto {

    static final byte[] MAGIC = "WKSHPSN1".getBytes(StandardCharsets.US_ASCII);
    /** Pre-rename magic; still accepted on decrypt so existing sync folders keep working. */
    static final byte[] LEGACY_MAGIC = "NEXUSSN1".getBytes(StandardCharsets.US_ASCII);
    static final int FORMAT_VERSION = 1;
    static final int SALT_LENGTH = 16;
    static final int IV_LENGTH = 12;
    static final int KEY_LENGTH_BITS = 256;
    static final int GCM_TAG_BITS = 128;
    static final int PBKDF2_ITERATIONS = 600_000;

    private SnapshotCrypto() {}

    public static byte[] encrypt(byte[] plaintext, char[] passphrase) throws SyncException {
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_LENGTH];
        random.nextBytes(salt);
        byte[] dek = new byte[KEY_LENGTH_BITS / 8];
        random.nextBytes(dek);
        try {
            SecretKey kek = deriveKek(passphrase, salt, PBKDF2_ITERATIONS);
            byte[] wrapIv = new byte[IV_LENGTH];
            random.nextBytes(wrapIv);
            byte[] wrappedDek = aesGcm(Cipher.ENCRYPT_MODE, kek, wrapIv, dek);

            byte[] payloadIv = new byte[IV_LENGTH];
            random.nextBytes(payloadIv);
            SecretKey dekKey = new SecretKeySpec(dek, "AES");
            byte[] ciphertext = aesGcm(Cipher.ENCRYPT_MODE, dekKey, payloadIv, plaintext);

            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(raw)) {
                out.write(MAGIC);
                out.writeInt(FORMAT_VERSION);
                out.writeInt(PBKDF2_ITERATIONS);
                out.writeShort(salt.length);
                out.write(salt);
                out.writeShort(wrapIv.length);
                out.write(wrapIv);
                out.writeInt(wrappedDek.length);
                out.write(wrappedDek);
                out.writeShort(payloadIv.length);
                out.write(payloadIv);
                out.writeInt(ciphertext.length);
                out.write(ciphertext);
            }
            return raw.toByteArray();
        } catch (GeneralSecurityException | IOException e) {
            throw new SyncException("Failed to encrypt snapshot", e);
        } finally {
            Arrays.fill(dek, (byte) 0);
        }
    }

    public static byte[] decrypt(byte[] blob, char[] passphrase) throws SyncException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(blob))) {
            byte[] magic = in.readNBytes(MAGIC.length);
            if (!Arrays.equals(magic, MAGIC) && !Arrays.equals(magic, LEGACY_MAGIC)) {
                throw new SyncException("Not a WorkShop sync snapshot.");
            }
            int version = in.readInt();
            if (version != FORMAT_VERSION) {
                throw new SyncException("Unsupported snapshot format version: " + version);
            }
            int iterations = in.readInt();
            byte[] salt = readCounted(in, 1024);
            byte[] wrapIv = readCounted(in, 64);
            byte[] wrappedDek = readCountedInt(in, 1024);
            byte[] payloadIv = readCounted(in, 64);
            byte[] ciphertext = readCountedInt(in, 64 * 1024 * 1024);

            SecretKey kek = deriveKek(passphrase, salt, iterations);
            byte[] dek;
            try {
                dek = aesGcm(Cipher.DECRYPT_MODE, kek, wrapIv, wrappedDek);
            } catch (GeneralSecurityException e) {
                throw new SyncException("Wrong passphrase or corrupt snapshot.", e);
            }
            try {
                SecretKey dekKey = new SecretKeySpec(dek, "AES");
                return aesGcm(Cipher.DECRYPT_MODE, dekKey, payloadIv, ciphertext);
            } finally {
                Arrays.fill(dek, (byte) 0);
            }
        } catch (SyncException e) {
            throw e;
        } catch (GeneralSecurityException | IOException e) {
            throw new SyncException("Failed to decrypt snapshot", e);
        }
    }

    private static SecretKey deriveKek(char[] passphrase, byte[] salt, int iterations)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(passphrase, salt, iterations, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] key = factory.generateSecret(spec).getEncoded();
            return new SecretKeySpec(key, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] aesGcm(int mode, SecretKey key, byte[] iv, byte[] input)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        return cipher.doFinal(input);
    }

    private static byte[] readCounted(DataInputStream in, int max) throws IOException, SyncException {
        int len = in.readUnsignedShort();
        if (len > max) {
            throw new SyncException("Corrupt snapshot header.");
        }
        return in.readNBytes(len);
    }

    private static byte[] readCountedInt(DataInputStream in, int max) throws IOException, SyncException {
        int len = in.readInt();
        if (len < 0 || len > max) {
            throw new SyncException("Corrupt snapshot payload.");
        }
        return in.readNBytes(len);
    }
}
