package kr.me.seesaw.framework.context.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

@Setter
@Getter
@Component
@ConfigurationProperties(prefix = "kr.me.seesaw")
public class SeesawApiProperties {

    private String filepath;

    private List<String> corsAllowedOrigins;

    private List<String> backofficeAllowedOrigins = List.of();

    private WebPush webPush = new WebPush();

    /** 웹 푸시 VAPID 설정. 키가 비어 있으면 웹 푸시 발송을 건너뛴다. */
    @Setter
    @Getter
    public static class WebPush {

        /** VAPID 공개 키(비압축 P-256, base64url) */
        private String publicKey;

        /** VAPID 개인 키(32바이트 P-256 d 값, base64url) */
        private String privateKey;

        /** VAPID subject(mailto: 또는 https: URL) */
        private String subject;

    }

}
