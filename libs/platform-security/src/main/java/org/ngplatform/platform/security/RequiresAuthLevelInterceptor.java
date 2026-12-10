package org.ngplatform.platform.security;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;

/** Enforces {@link RequiresAuthLevel} before the method runs. */
@RequiresAuthLevel
@Interceptor
@Priority(Interceptor.Priority.PLATFORM_AFTER + 10)
public class RequiresAuthLevelInterceptor {

    @Inject
    CurrentCaller caller;

    @AroundInvoke
    Object check(InvocationContext ctx) throws Exception {
        RequiresAuthLevel binding = ctx.getMethod().getAnnotation(RequiresAuthLevel.class);
        if (binding == null) {
            binding = ctx.getMethod().getDeclaringClass().getAnnotation(RequiresAuthLevel.class);
        }
        caller.requireAuthLevel(binding != null ? binding.value() : AuthLevels.STEP_UP);
        return ctx.proceed();
    }
}
