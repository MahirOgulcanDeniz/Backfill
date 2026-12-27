package com.backfill.web;

import java.io.IOException;
import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

// Unknown paths return index.html, so Angular routes survive a refresh.
@Configuration
class SpaConfig implements WebMvcConfigurer {

    private static final String STATIC = "classpath:/static/";

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // content hash in the name
        registry.addResourceHandler("/*.js", "/*.css", "/media/**")
                .addResourceLocations(STATIC, STATIC + "media/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC)
                .setCacheControl(CacheControl.noCache())
                // Files in the jar have a fixed date, so browsers would keep an old index.html.
                .setUseLastModified(false)
                .resourceChain(true)
                .addResolver(new IndexFallbackResolver());
    }

    private static class IndexFallbackResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String path, Resource location) throws IOException {
            Resource requested = super.getResource(path, location);
            if (requested != null || path.startsWith("api/") || path.contains(".")) {
                return requested;
            }
            Resource index = new ClassPathResource("static/index.html");
            return index.exists() ? index : null;
        }
    }
}
