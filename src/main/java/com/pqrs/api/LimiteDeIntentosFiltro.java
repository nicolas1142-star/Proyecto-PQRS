package com.pqrs.api;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Límite simple por IP sobre los endpoints expuestos al público: frena la enumeración de radicados
 * (PQRS-2026-000001, 000002, ...) y la fuerza bruta de contraseñas.
 * Está en memoria (sirve para una sola instancia). Detrás de un proxy, configure
 * server.forward-headers-strategy=framework para que getRemoteAddr() sea la IP real.
 */
@Component
public class LimiteDeIntentosFiltro extends OncePerRequestFilter {
    private static final long VENTANA_MS = 60_000;

    private final Map<String, Deque<Long>> ventanas = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
        throws ServletException, IOException {
        String uri = req.getRequestURI();
        String metodo = req.getMethod();

        int max = 0;
        String grupo = "";
        if ("GET".equals(metodo) && uri.startsWith("/api/publico/pqrs/")) { max = 30; grupo = "consulta"; }
        else if ("POST".equals(metodo) && uri.equals("/api/publico/pqrs")) { max = 10; grupo = "radicar"; }
        else if ("POST".equals(metodo) && uri.equals("/api/auth/login")) { max = 10; grupo = "login"; }

        if (max > 0 && !permitir(grupo + ":" + req.getRemoteAddr(), max)) {
            res.setStatus(429);
            res.setContentType("application/json;charset=UTF-8");
            res.getOutputStream().write(
                "{\"error\":\"Demasiados intentos. Espera un minuto e inténtalo de nuevo.\",\"campos\":{}}"
                    .getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(req, res);
    }

    private boolean permitir(String clave, int max) {
        if (ventanas.size() > 10_000) ventanas.clear();   // evita crecer sin límite
        Deque<Long> d = ventanas.computeIfAbsent(clave, k -> new ArrayDeque<>());
        long ahora = System.currentTimeMillis();
        synchronized (d) {
            while (!d.isEmpty() && ahora - d.peekFirst() > VENTANA_MS) d.pollFirst();
            if (d.size() >= max) return false;
            d.addLast(ahora);
            return true;
        }
    }
}
