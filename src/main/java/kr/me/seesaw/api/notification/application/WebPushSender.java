package kr.me.seesaw.api.notification.application;

import com.zerodeplibs.webpush.PushSubscription;
import com.zerodeplibs.webpush.VAPIDKeyPair;
import com.zerodeplibs.webpush.VAPIDKeyPairs;
import com.zerodeplibs.webpush.httpclient.StandardHttpClientRequestPreparer;
import com.zerodeplibs.webpush.key.PrivateKeySources;
import com.zerodeplibs.webpush.key.PublicKeySources;
import kr.me.seesaw.framework.context.properties.SeesawApiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** VAPID 서명과 aes128gcm 암호화로 푸시 서비스에 메시지를 보낸다. */
@Slf4j
@Component
public class WebPushSender {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final VAPIDKeyPair keyPair;

    private final String subject;

    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    public WebPushSender(SeesawApiProperties properties) {
        SeesawApiProperties.WebPush webPush = properties.getWebPush();
        if (!StringUtils.hasText(webPush.getPublicKey()) || !StringUtils.hasText(webPush.getPrivateKey())
                || !StringUtils.hasText(webPush.getSubject())) {
            log.warn("VAPID 설정(kr.me.seesaw.web-push)이 없어 웹 푸시를 보내지 않습니다.");
            this.keyPair = null;
            this.subject = null;
            return;
        }
        this.keyPair = VAPIDKeyPairs.of(
                PrivateKeySources.ofECPrivateKey(toPrivateKey(webPush.getPrivateKey())),
                PublicKeySources.ofUncompressedBytes(decode(webPush.getPublicKey()))
        );
        this.subject = webPush.getSubject();
    }

    /** base64url로 인코딩된 32바이트 P-256 개인 키(d)를 ECPrivateKey로 바꾼다. */
    private static ECPrivateKey toPrivateKey(String privateKey) {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            ECParameterSpec spec = parameters.getParameterSpec(ECParameterSpec.class);
            ECPrivateKeySpec keySpec = new ECPrivateKeySpec(new BigInteger(1, decode(privateKey)), spec);
            return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(keySpec);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("VAPID 개인 키 형식이 올바르지 않습니다.", e);
        }
    }

    private static byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value.trim());
    }

    public boolean isConfigured() {
        return keyPair != null;
    }

    public Optional<String> getPublicKey() {
        return Optional.ofNullable(keyPair).map(VAPIDKeyPair::extractPublicKeyInUncompressedFormAsString);
    }

    /** 푸시 서비스의 HTTP 상태 코드를 돌려준다. */
    public int send(String endpoint, String p256dh, String auth, String payload) throws IOException, InterruptedException {
        HttpResponse<Void> response = httpClient.send(createRequest(endpoint, p256dh, auth, payload),
                HttpResponse.BodyHandlers.discarding());
        return response.statusCode();
    }

    HttpRequest createRequest(String endpoint, String p256dh, String auth, String payload) {
        if (keyPair == null) {
            throw new IllegalStateException("VAPID 설정이 없습니다.");
        }
        PushSubscription.Keys keys = new PushSubscription.Keys();
        keys.setP256dh(p256dh);
        keys.setAuth(auth);
        PushSubscription subscription = new PushSubscription();
        subscription.setEndpoint(endpoint);
        subscription.setKeys(keys);
        return StandardHttpClientRequestPreparer.getBuilder()
                .pushSubscription(subscription)
                .vapidJWTExpiresAfter(12, TimeUnit.HOURS)
                .vapidJWTSubject(subject)
                .pushMessage(payload)
                .ttl(1, TimeUnit.DAYS)
                .urgencyNormal()
                .build(keyPair)
                .toRequestBuilder()
                .timeout(TIMEOUT)
                .build();
    }

}
