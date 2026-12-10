package kr.me.seesaw.api.notification.application;

import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.net.http.HttpRequest;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebPushSenderTest {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    @Test
    void VAPID_설정이_없으면_발송하지_않는다() {
        WebPushSender sender = new WebPushSender(new SeesawApiProperties());

        assertFalse(sender.isConfigured());
        assertTrue(sender.getPublicKey().isEmpty());
    }

    @Test
    void base64url_키로_VAPID_서명과_aes128gcm_암호화_요청을_만든다() throws Exception {
        KeyPair vapid = generate();
        String publicKey = ENCODER.encodeToString(uncompressed((ECPublicKey) vapid.getPublic()));
        SeesawApiProperties properties = new SeesawApiProperties();
        properties.getWebPush().setPublicKey(publicKey);
        properties.getWebPush().setPrivateKey(ENCODER.encodeToString(fixed32(((ECPrivateKey) vapid.getPrivate()).getS())));
        properties.getWebPush().setSubject("mailto:test@test.local");
        WebPushSender sender = new WebPushSender(properties);

        byte[] auth = new byte[16];
        new java.security.SecureRandom().nextBytes(auth);
        HttpRequest request = sender.createRequest("https://push.test.local/send/abc",
                ENCODER.encodeToString(uncompressed((ECPublicKey) generate().getPublic())), ENCODER.encodeToString(auth),
                "{\"title\":\"제목\"}");

        assertEquals(publicKey, sender.getPublicKey().orElseThrow());
        assertEquals("POST", request.method());
        assertEquals("aes128gcm", request.headers().firstValue("Content-Encoding").orElseThrow());
        assertTrue(request.headers().firstValue("Authorization").orElseThrow().startsWith("vapid t="));
        assertTrue(request.headers().firstValue("Authorization").orElseThrow().endsWith("k=" + publicKey));
        assertTrue(request.headers().firstValue("TTL").isPresent());
    }

    private static KeyPair generate() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static byte[] uncompressed(ECPublicKey key) {
        byte[] bytes = new byte[65];
        bytes[0] = 0x04;
        System.arraycopy(fixed32(key.getW().getAffineX()), 0, bytes, 1, 32);
        System.arraycopy(fixed32(key.getW().getAffineY()), 0, bytes, 33, 32);
        return bytes;
    }

    private static byte[] fixed32(BigInteger value) {
        byte[] bytes = value.toByteArray();
        byte[] fixed = new byte[32];
        int length = Math.min(bytes.length, 32);
        System.arraycopy(bytes, bytes.length - length, fixed, 32 - length, length);
        return fixed;
    }

}
