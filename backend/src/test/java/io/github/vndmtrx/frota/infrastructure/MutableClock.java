package io.github.vndmtrx.frota.infrastructure;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

public class MutableClock extends Clock {

	public static final Instant DEFAULT_INSTANT = Instant.parse("2026-12-24T12:00:00Z");

	private final AtomicReference<Instant> currentInstant;
	private final ZoneId zone;

	public MutableClock() {
		this(DEFAULT_INSTANT, ZoneOffset.UTC);
	}

	public MutableClock(Instant initialInstant, ZoneId zone) {
		this.currentInstant = new AtomicReference<>(initialInstant);
		this.zone = zone;
	}

	@Override
	public ZoneId getZone() {
		return zone;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return new MutableClock(currentInstant.get(), zone);
	}

	@Override
	public Instant instant() {
		return currentInstant.get();
	}

	public void setInstant(Instant instant) {
		currentInstant.set(instant);
	}

	public void advanceBy(Duration duration) {
		currentInstant.updateAndGet(cur -> cur.plus(duration));
	}

	public void reset() {
		currentInstant.set(DEFAULT_INSTANT);
	}
}
