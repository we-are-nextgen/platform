package org.ngplatform.platform.i18n;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

import java.util.List;

/** platform.i18n.* settings (LLD 8 and 10). */
@ConfigMapping(prefix = "platform.i18n")
public interface I18nConfig {

    /** BCP 47 tags in order of preference. English only at launch (D38). */
    @WithDefault("en")
    List<String> supportedLocales();

    @WithDefault("en")
    String defaultLocale();
}
