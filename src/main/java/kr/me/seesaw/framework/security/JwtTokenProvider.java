package kr.me.seesaw.framework.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import kr.me.seesaw.api.security.dto.JsonWebToken;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class JwtTokenProvider {

    private final String secretKey;

    public enum Purpose { WEB, BACKOFFICE }

    /** 토큰 용도를 나타내는 권한명 접두사. */
    public static final String PURPOSE_AUTHORITY_PREFIX = "TOKEN_PURPOSE_";

    /** 웹 토큰에 부여되는 권한명. */
    public static final String WEB_PURPOSE_AUTHORITY = PURPOSE_AUTHORITY_PREFIX + "WEB";

    /** 백오피스 토큰에 부여되는 권한명. */
    public static final String BACKOFFICE_PURPOSE_AUTHORITY = PURPOSE_AUTHORITY_PREFIX + "BACKOFFICE";

    public record RefreshContext(String username, Purpose purpose, String siteId, Long backofficeTokenVersion) {}

    // 액세스 토큰 만료 시간: 1시간
    private static final long ACCESS_TOKEN_EXPIRATION = 1000 * 60 * 60;

    // 리프레시 토큰 만료 시간: 14일
    private static final long REFRESH_TOKEN_EXPIRATION = 1000 * 60 * 60 * 24 * 14;

    /**
     * 사용자 정보를 기반으로 액세스 토큰과 리프레시 토큰을 생성합니다.
     *
     * @param userPrincipal 사용자 정보
     * @return 토큰 정보 객체
     */
    public JsonWebToken generateTokenInfo(UserPrincipal userPrincipal) {
        return generateTokenInfo(userPrincipal, 0L);
    }

    public JsonWebToken generateTokenInfo(UserPrincipal userPrincipal, long version) {
        Collection<String> authorities = userPrincipal.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return generateTokenInfo(userPrincipal.getUsername(), userPrincipal.getUser().getId(), authorities, Purpose.BACKOFFICE, null, version, userPrincipal.getUser().getCredentialsExpiredDate());
    }

    public JsonWebToken generateTokenInfo(String username, String userId, Collection<String> authorities) {
        return generateTokenInfo(username, userId, authorities, Purpose.BACKOFFICE, null);
    }

    public JsonWebToken generateTokenInfo(UserPrincipal principal, Purpose purpose, String siteId) {
        return generateTokenInfo(principal, purpose, siteId, 0L);
    }

    public JsonWebToken generateTokenInfo(UserPrincipal principal, Purpose purpose, String siteId, long version) {
        Collection<String> authorities = principal.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        return generateTokenInfo(principal.getUsername(), principal.getUser().getId(), authorities, purpose, siteId, version, purpose == Purpose.BACKOFFICE ? principal.getUser().getCredentialsExpiredDate() : null);
    }

    public JsonWebToken generateTokenInfo(String username, String userId, Collection<String> authorities, Purpose purpose, String siteId) {
        return generateTokenInfo(username, userId, authorities, purpose, siteId, 0L, null);
    }

    private JsonWebToken generateTokenInfo(String username, String userId, Collection<String> authorities, Purpose purpose, String siteId, long version, LocalDateTime passwordExpiresAt) {
        if (purpose == null || (purpose == Purpose.WEB && (siteId == null || siteId.isBlank()))) {
            throw new IllegalArgumentException("토큰 용도 또는 사이트가 올바르지 않습니다.");
        }
        String accessToken = generateAccessToken(username, userId, authorities, purpose, siteId, version, passwordExpiresAt);
        String refreshToken = generateRefreshToken(username, purpose, siteId, version);
        return new JsonWebToken(accessToken, refreshToken, ACCESS_TOKEN_EXPIRATION);
    }

    /**
     * 계정 인증 주체 정보를 암호화한 액세스 토큰을 반환합니다.
     */
    private String generateAccessToken(String username, String userId, Collection<String> authorities, Purpose purpose, String siteId, long version, LocalDateTime passwordExpiresAt) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + ACCESS_TOKEN_EXPIRATION);
        SecretKey secretKey = Keys.hmacShaKeyFor(this.secretKey.getBytes(StandardCharsets.UTF_8));

        return Jwts.builder()
                .setSubject(username)
                .claim("userId", userId)
                .claim("authorities", authorities)
                .claim("tokenType", "ACCESS")
                .claim("purpose", purpose.name())
                .claim("backofficeVersion", purpose == Purpose.BACKOFFICE ? version : null)
                .claim("passwordExpiresAt", passwordExpiresAt == null ? null : passwordExpiresAt.toString())
                .claim("siteId", siteId)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 리프레시 토큰을 생성합니다.
     */
    private String generateRefreshToken(String username, Purpose purpose, String siteId, long version) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + REFRESH_TOKEN_EXPIRATION);
        SecretKey secretKey = Keys.hmacShaKeyFor(this.secretKey.getBytes(StandardCharsets.UTF_8));

        return Jwts.builder()
                .setSubject(username)
                .setId(UUID.randomUUID().toString()) // 토큰 ID 설정
                .claim("tokenType", "REFRESH")
                .claim("purpose", purpose.name())
                .claim("backofficeVersion", purpose == Purpose.BACKOFFICE ? version : null)
                .claim("siteId", siteId)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(secretKey, SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 리프레시 토큰을 검증하고 사용자명을 반환합니다.
     *
     * @param refreshToken 리프레시 토큰
     * @return 사용자명
     */
    public RefreshContext validateRefreshToken(String refreshToken) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(this.secretKey.getBytes(StandardCharsets.UTF_8));

            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(refreshToken)
                    .getBody();

            Purpose purpose = validateClaims(claims, "REFRESH");
            return new RefreshContext(claims.getSubject(), purpose, claims.get("siteId", String.class), version(claims, purpose));
        } catch (SignatureException e) {
            throw new BadCredentialsException("유효하지 않은 JWT 서명입니다.");
        } catch (MalformedJwtException e) {
            throw new BadCredentialsException("유효하지 않은 JWT 토큰입니다.");
        } catch (ExpiredJwtException e) {
            throw new BadCredentialsException("만료된 JWT 토큰입니다.");
        } catch (UnsupportedJwtException e) {
            throw new BadCredentialsException("지원되지 않는 JWT 토큰입니다.");
        } catch (IllegalArgumentException e) {
            throw new BadCredentialsException("JWT 토큰이 비어있습니다.");
        }
    }

    /**
     * JWT 토큰을 검증하고 인증 객체를 반환합니다.
     *
     * @param token JWT 토큰
     * @return 인증 객체
     */
    public Authentication validateTokenAndGetAuthentication(String token) {
        try {
            SecretKey secretKey = Keys.hmacShaKeyFor(this.secretKey.getBytes(StandardCharsets.UTF_8));

            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(secretKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

            Purpose purpose = validateClaims(claims, "ACCESS");
            version(claims, purpose);
            String username = claims.getSubject();
            List<?> authoritiesList = claims.get("authorities", List.class);

            Collection<GrantedAuthority> authorities = authoritiesList.stream()
                    .map(authority -> new SimpleGrantedAuthority(authority.toString()))
                    .collect(Collectors.toList());

            authorities.add(new SimpleGrantedAuthority(PURPOSE_AUTHORITY_PREFIX + purpose.name()));

            // 인증된 사용자 정보를 담은 Authentication 객체 생성
            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(username, null, authorities);
            authentication.setDetails(claims.get("siteId", String.class));
            return authentication;
        } catch (SignatureException e) {
            throw new BadCredentialsException("유효하지 않은 JWT 서명입니다.");
        } catch (MalformedJwtException e) {
            throw new BadCredentialsException("유효하지 않은 JWT 토큰입니다.");
        } catch (ExpiredJwtException e) {
            throw new BadCredentialsException("만료된 JWT 토큰입니다.");
        } catch (UnsupportedJwtException e) {
            throw new BadCredentialsException("지원되지 않는 JWT 토큰입니다.");
        } catch (IllegalArgumentException e) {
            throw new BadCredentialsException("JWT 토큰이 비어있습니다.");
        }
    }

    public long getBackofficeVersion(String token) {
        Claims claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8)))
                .build().parseClaimsJws(token).getBody();
        return version(claims, validateClaims(claims, "ACCESS"));
    }

    public LocalDateTime getPasswordExpiresAt(String token) {
        Claims claims = Jwts.parserBuilder().setSigningKey(Keys.hmacShaKeyFor(secretKey.getBytes(StandardCharsets.UTF_8)))
                .build().parseClaimsJws(token).getBody();
        if (validateClaims(claims, "ACCESS") != Purpose.BACKOFFICE) throw new BadCredentialsException("토큰 용도가 올바르지 않습니다.");
        String value = claims.get("passwordExpiresAt", String.class);
        return value == null ? null : LocalDateTime.parse(value);
    }

    private Long version(Claims claims, Purpose purpose) {
        if (purpose == Purpose.WEB) return null;
        Number version = claims.get("backofficeVersion", Number.class);
        if (version == null || version.longValue() < 0) throw new BadCredentialsException("토큰 버전이 유효하지 않습니다.");
        return version.longValue();
    }

    private Purpose validateClaims(Claims claims, String expectedType) {
        String type = claims.get("tokenType", String.class);
        String purposeValue = claims.get("purpose", String.class);
        if (!expectedType.equals(type) || purposeValue == null || claims.getSubject() == null) {
            throw new BadCredentialsException("토큰 종류 또는 용도가 올바르지 않습니다.");
        }
        try {
            Purpose purpose = Purpose.valueOf(purposeValue);
            String siteId = claims.get("siteId", String.class);
            if (purpose == Purpose.WEB && (siteId == null || siteId.isBlank())) {
                throw new BadCredentialsException("웹 토큰에 사이트 정보가 없습니다.");
            }
            return purpose;
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("토큰 용도가 올바르지 않습니다.");
        }
    }

}
