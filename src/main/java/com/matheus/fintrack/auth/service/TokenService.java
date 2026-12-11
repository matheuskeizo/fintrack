package com.matheus.fintrack.auth.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.matheus.fintrack.auth.dto.TokenResponse;
import com.matheus.fintrack.config.JwtProperties;
import com.matheus.fintrack.usuario.model.Usuario;

@Service
public class TokenService {

    private final JwtEncoder codificador;
    private final JwtProperties propriedades;
    private final Clock relogio;

    public TokenService(JwtEncoder codificador, JwtProperties propriedades, Clock relogio) {
        this.codificador = codificador;
        this.propriedades = propriedades;
        this.relogio = relogio;
    }

    public TokenResponse emitir(Usuario usuario) {
        Instant emitidoEm = relogio.instant();
        Instant expiraEm = emitidoEm.plus(propriedades.expiracao());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(propriedades.emissor())
                .subject(String.valueOf(usuario.getId()))
                .issuedAt(emitidoEm)
                .expiresAt(expiraEm)
                .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = codificador.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
        return new TokenResponse(TokenResponse.TIPO_BEARER, token, propriedades.expiracao().toSeconds());
    }
}
