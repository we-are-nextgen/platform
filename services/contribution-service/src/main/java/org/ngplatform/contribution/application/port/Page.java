package org.ngplatform.contribution.application.port;

import java.util.List;
import java.util.function.Function;

/** One page of a list, with the cursor for the next page or null on the last page (LLD 23 conventions). */
public record Page<T>(List<T> items, String nextCursor) {

    public <R> Page<R> map(Function<T, R> f) {
        return new Page<>(items.stream().map(f).toList(), nextCursor);
    }
}
