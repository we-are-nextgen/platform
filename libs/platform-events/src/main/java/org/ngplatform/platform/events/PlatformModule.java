package org.ngplatform.platform.events;

import jakarta.inject.Qualifier;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the service module a bean belongs to, by its context ("project"). Several modules can run in one
 * deployment (D37), each with its own database schema and exchange, so an {@link Outbox} or {@link Inbox} is
 * always injected with its module: {@code @PlatformModule("project") Outbox outbox}. Leaving it out, or naming a
 * module that is not there, fails the build instead of writing to another module's tables.
 */
@Qualifier
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.PARAMETER, ElementType.FIELD, ElementType.METHOD})
public @interface PlatformModule {

    String value();
}
