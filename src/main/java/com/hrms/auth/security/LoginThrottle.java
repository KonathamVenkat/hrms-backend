package com.hrms.auth.security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts failed sign-ins per key (a client address, or a username that has no account) inside a 15-minute window
 * that starts at the first failure. The login uses it to block one address after many failures, whatever accounts
 * they were for, and to lock an unknown username exactly like a real account, so the answers never show which names
 * exist.
 *
 * <p>Kept in memory: a restart forgets the counts, and two application instances each count their own.
 * ponytail: single-instance counter; move it to the database or a shared cache if the backend ever runs on more than
 * one node.</p>
 */
@Component
public class LoginThrottle {

    /** Default for {@code hrms.auth.max-failures-per-address}. */
    public static final int DEFAULT_MAX_FAILURES_PER_ADDRESS = 20;
    /** Failed sign-ins for one name before it locks: the same count as a real account's lock. */
    public static final int MAX_FAILURES_PER_NAME = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);

    /** Upper bound on the keys held; expired ones are dropped first when it is reached. */
    private static final int MAX_KEYS = 50_000;

    private record Count(Instant start, int failures) {}

    private final int maxFailuresPerAddress;
    private final Clock clock;
    private final Map<String, Count> counts = new ConcurrentHashMap<>();

    /**
     * @param maxFailuresPerAddress failed sign-ins from one address inside the window before it is refused. An office
     *     whose staff all reach the server through one shared address counts as one address, so raise it there.
     */
    @Autowired
    public LoginThrottle(@Value("${hrms.auth.max-failures-per-address:" + DEFAULT_MAX_FAILURES_PER_ADDRESS + "}")
                         int maxFailuresPerAddress) {
        this(maxFailuresPerAddress, Clock.systemUTC());
    }

    public LoginThrottle(Clock clock) {
        this(DEFAULT_MAX_FAILURES_PER_ADDRESS, clock);
    }

    public LoginThrottle(int maxFailuresPerAddress, Clock clock) {
        if (maxFailuresPerAddress < 1) {
            throw new IllegalArgumentException("hrms.auth.max-failures-per-address must be at least 1");
        }
        this.maxFailuresPerAddress = maxFailuresPerAddress;
        this.clock = clock;
    }

    public int maxFailuresPerAddress() {
        return maxFailuresPerAddress;
    }

    /** Failures recorded for the key inside its current window (0 once the window has passed). */
    public int failures(String key) {
        Count c = counts.get(key);
        return c == null || expired(c) ? 0 : c.failures();
    }

    /** Records one failure for the key and returns the count inside its window, this one included. */
    public int recordFailure(String key) {
        if (counts.size() >= MAX_KEYS) {
            counts.values().removeIf(this::expired);
        }
        return counts.compute(key, (k, c) ->
            c == null || expired(c) ? new Count(clock.instant(), 1) : new Count(c.start(), c.failures() + 1)
        ).failures();
    }

    private boolean expired(Count c) {
        return !clock.instant().isBefore(c.start().plus(WINDOW));
    }
}
