package com.deepconnect.ats.tenant.service;

import com.deepconnect.ats.common.security.EncryptionUtil;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantSmtpSecretTest {
    @Test
    void encryptsWithFreshNonceAndAuthenticatesCiphertext() throws Exception {
        EncryptionUtil keys = mock(EncryptionUtil.class);
        SecretKeySpec key = new SecretKeySpec(new byte[32], "AES");
        when(keys.getEncryptionKey()).thenReturn(key);
        TenantSmtpSecret secret = new TenantSmtpSecret(keys);
        String first = secret.encrypt("test-password");
        String second = secret.encrypt("test-password");
        assertEquals("test-password", secret.decrypt(first));
        assertNotEquals(first, second);
        byte[] encoded = Base64.getDecoder().decode(first);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(encoded, 12)));
        assertEquals("test-password", new String(cipher.doFinal(Arrays.copyOfRange(encoded, 12, encoded.length)), StandardCharsets.UTF_8));
        encoded[encoded.length - 1] ^= 1;
        assertThrows(IllegalStateException.class, () -> secret.decrypt(Base64.getEncoder().encodeToString(encoded)));
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOf(encoded, 12)));
        assertThrows(javax.crypto.AEADBadTagException.class, () -> cipher.doFinal(Arrays.copyOfRange(encoded, 12, encoded.length)));
    }
}
