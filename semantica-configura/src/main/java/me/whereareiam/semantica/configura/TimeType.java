package me.whereareiam.semantica.configura;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAccessor;
import java.util.Arrays;
import java.util.function.Function;

/**
 * The types of a date or time a message shows. Each is written as its ISO text, which alone does not tell an instant
 * from a date-time at the offset {@code Z}.
 */
@RequiredArgsConstructor
enum TimeType {
	INSTANT("instant", Instant.class, Instant::parse),
	ZONED("zoned", ZonedDateTime.class, ZonedDateTime::parse),
	OFFSET("offset", OffsetDateTime.class, OffsetDateTime::parse),
	LOCAL("local", LocalDateTime.class, LocalDateTime::parse),
	DATE("date", LocalDate.class, LocalDate::parse),
	TIME("time", LocalTime.class, LocalTime::parse);

	@Getter
	private final String name;
	private final Class<? extends TemporalAccessor> type;
	private final Function<String, TemporalAccessor> parser;

	static @Nullable TimeType of(@NotNull TemporalAccessor time) {
		return Arrays.stream(values()).filter(candidate -> candidate.type.isInstance(time)).findFirst().orElse(null);
	}

	static @Nullable TimeType named(@NotNull String name) {
		return Arrays.stream(values()).filter(candidate -> candidate.name.equals(name)).findFirst().orElse(null);
	}

	@NotNull TemporalAccessor parse(@NotNull String text) {
		return parser.apply(text);
	}
}
