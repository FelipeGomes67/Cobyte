package com.cobyte.api.config;

import org.springframework.http.client.ClientHttpRequestInterceptor;
import java.net.URI;
import java.util.Locale;

/** Credencial restrita a origem HTTPS do Dev Tunnel configurado. */
public final class DevTunnelAutenticacao {
    private DevTunnelAutenticacao() {}

    public static ClientHttpRequestInterceptor interceptor(URI destino, String token) {
        String credencial = token == null ? "" : token.strip();
        if (credencial.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("DEV_TUNNEL_TOKEN invalido");
        }
        boolean habilitado = !credencial.isEmpty()
                && "https".equalsIgnoreCase(destino.getScheme())
                && destino.getHost() != null
                && destino.getHost().toLowerCase(Locale.ROOT).endsWith(".devtunnels.ms")
                && destino.getUserInfo() == null;
        return (request, body, execution) -> {
            URI uri = request.getURI();
            if (habilitado && "https".equalsIgnoreCase(uri.getScheme())
                    && destino.getHost().equalsIgnoreCase(uri.getHost())
                    && porta(destino) == porta(uri)) {
                request.getHeaders().set("X-Tunnel-Authorization", "tunnel " + credencial);
            }
            return execution.execute(request, body);
        };
    }

    private static int porta(URI uri) {
        return uri.getPort() < 0 ? 443 : uri.getPort();
    }
}
