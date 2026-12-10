package org.ngplatform.platform.rest;

import org.ngplatform.platform.errors.PlatformException;
import org.ngplatform.platform.errors.SharedErrorCodes;

/** ETag and If-Match handling for optimistic locking: the ETag is the aggregate's version in quotes. */
public final class ETags {

    private ETags() {
    }

    public static String of(long version) {
        return "\"" + version + "\"";
    }

    /**
     * Checks If-Match against the current version.
     *
     * @throws PlatformException PRECONDITION_REQUIRED (428) when missing, PRECONDITION_FAILED (412) when stale
     */
    public static void requireMatch(String ifMatch, long currentVersion) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new PlatformException(SharedErrorCodes.PRECONDITION_REQUIRED, 428, "If-Match is required");
        }
        for (String candidate : ifMatch.split(",")) {
            String tag = candidate.trim();
            if (tag.equals("*") || tag.replaceFirst("^W/", "").equals(of(currentVersion))) {
                return;
            }
        }
        throw new PlatformException(SharedErrorCodes.PRECONDITION_FAILED, 412,
                "The resource changed; current version is " + currentVersion);
    }
}
