package com.smarthub.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Na serwerze backend serwuje tez zbudowany front (bun run build -> dist): jeden adres dla tabletu,
 * jedno HTTPS (tailscale serve -> :8080), bez CORS. Wlaczone, gdy ustawiono FRONTEND_DIR.
 * Nieznane sciezki (poza /api i /ws) -> index.html (router Vue).
 */
@Configuration
public class FrontendConfig implements WebMvcConfigurer {

    private final String dir;

    public FrontendConfig(@Value("${hub.frontend.dir:}") String dir) {
        this.dir = dir == null ? "" : dir.trim();
    }

    /** "/" -> index.html (sam handler plikow nie obsluguje katalogu glownego). */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (!dir.isEmpty()) registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (dir.isEmpty()) return;
        String location = Path.of(dir).toAbsolutePath().normalize().toUri().toString();
        registry.addResourceHandler("/**")
                .addResourceLocations(location.endsWith("/") ? location : location + "/")
                .resourceChain(false)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource base) throws IOException {
                        Resource r = base.createRelative(path);
                        if (r.exists() && r.isReadable()) return r;
                        if (path.startsWith("api/") || path.startsWith("ws/") || path.startsWith("actuator/")) return null;
                        return base.createRelative("index.html");
                    }
                });
    }
}
