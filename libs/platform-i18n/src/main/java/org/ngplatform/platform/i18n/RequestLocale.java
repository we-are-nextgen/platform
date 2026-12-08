package org.ngplatform.platform.i18n;

import jakarta.enterprise.context.RequestScoped;

import java.util.Locale;

/** The language resolved for the current request. Set by {@link LocaleFilter}; English until then. */
@RequestScoped
public class RequestLocale {

    private Locale locale = Locale.ENGLISH;

    public Locale get() {
        return locale;
    }

    void set(Locale locale) {
        this.locale = locale;
    }
}
