package org.ngplatform.platform.events;

import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Event type and routing key rules (LLD 6, 23.9): {@code platform.<context>.<event>.v<version>}, where the
 * event part is the kebab-case event name without its context word, for example ContributionAttested in
 * context contribution becomes {@code platform.contribution.attested.v1}. The same string is the
 * CloudEvents type and the RabbitMQ routing key. Exchange: {@code platform.<context>}; queue:
 * {@code <consumer>.<source context>}.
 */
public final class EventTypes {

    private static final Pattern CAMEL_BOUNDARY = Pattern.compile("(?<!^)(?=[A-Z])");
    private static final Pattern TYPE = Pattern.compile("^platform\\.[a-z-]+\\.[a-z0-9-]+\\.v\\d+$");

    /** Word dropped from the start of event names, per context. */
    private static final Map<String, String> CONTEXT_WORD = Map.of(
            "project", "project",
            "contribution", "contribution",
            "skill", "skill",
            "repo", "repository",
            "reward", "reward");

    private EventTypes() {
    }

    public static String type(String context, String eventName, int version) {
        String kebab = CAMEL_BOUNDARY.matcher(eventName).replaceAll("-").toLowerCase(Locale.ROOT);
        String word = CONTEXT_WORD.get(context);
        if (word != null && kebab.startsWith(word + "-")) {
            kebab = kebab.substring(word.length() + 1);
        }
        return "platform." + context + "." + kebab + ".v" + version;
    }

    public static String type(String context, String eventName) {
        return type(context, eventName, 1);
    }

    public static boolean isValid(String type) {
        return TYPE.matcher(type).matches();
    }

    /** The context part of a type, for example "contribution" in platform.contribution.attested.v1. */
    public static String contextOf(String type) {
        if (!isValid(type)) {
            throw new IllegalArgumentException("not a platform event type: " + type);
        }
        return type.split("\\.")[1];
    }

    public static String exchange(String context) {
        return "platform." + context;
    }

    public static String queue(String consumerContext, String sourceContext) {
        return consumerContext + "." + sourceContext;
    }

    public static String source(String serviceName) {
        return "/platform/" + serviceName;
    }
}
