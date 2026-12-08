package org.ngplatform.platform.i18n;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.HttpHeaders;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;
import org.jboss.resteasy.reactive.server.ServerResponseFilter;

import java.util.Locale;

/** Resolves the request language from Accept-Language and echoes it in Content-Language. */
@ApplicationScoped
public class LocaleFilter {

    private final LocaleResolver resolver;
    private final RequestLocale requestLocale;

    @Inject
    public LocaleFilter(I18nConfig config, RequestLocale requestLocale) {
        this.resolver = LocaleResolver.of(config.supportedLocales(), config.defaultLocale());
        this.requestLocale = requestLocale;
    }

    @ServerRequestFilter(preMatching = true)
    public void resolveLocale(ContainerRequestContext request) {
        requestLocale.set(resolver.resolve(request.getHeaderString(HttpHeaders.ACCEPT_LANGUAGE)));
    }

    @ServerResponseFilter
    public void addContentLanguage(ContainerResponseContext response) {
        Locale locale = requestLocale.get();
        if (!response.getHeaders().containsKey(HttpHeaders.CONTENT_LANGUAGE)) {
            response.getHeaders().putSingle(HttpHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
        }
    }
}
