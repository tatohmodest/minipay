package com.minipay.security;

import com.minipay.domain.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Issues session tokens: a JWT whose subject is the user id, signed with HMAC-SHA256.
 * The "scope" claim is the role ("user" or "admin"); Spring Security turns it into the authority
 * SCOPE_admin, which the /api/admin/** rule requires. Nobody can add "admin" without the secret.
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final SessionProperties props;

    public TokenService(JwtEncoder encoder, SessionProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("minipay")
                .subject(user.getId().toString())
                .claim("scope", user.isAdmin() ? "admin" : "user")
                .issuedAt(now)
                .expiresAt(now.plus(props.ttl()))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
