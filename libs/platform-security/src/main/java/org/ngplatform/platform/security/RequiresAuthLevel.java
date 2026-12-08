package org.ngplatform.platform.security;

import jakarta.enterprise.util.Nonbinding;
import jakarta.interceptor.InterceptorBinding;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a resource method or use case that needs step-up (x-protection stepUp: true).
 * A token below the level gets 401 STEP_UP_REQUIRED.
 */
@InterceptorBinding
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface RequiresAuthLevel {

    @Nonbinding
    String value() default AuthLevels.STEP_UP;
}
