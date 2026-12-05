package com.supportdesk.backend.sla;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.springframework.stereotype.Component;

/**
 * Fixed Mon-Fri 09:00-17:00 UTC business calendar (no holidays) used to compute SLA due
 * dates and pause durations. Pure functions of the {@link Instant}s passed in, so tests
 * can exercise them deterministically without touching the injectable {@code Clock}.
 */
@Component
public class BusinessHoursCalendar {

    private static final ZoneOffset ZONE = ZoneOffset.UTC;
    private static final LocalTime BUSINESS_START = LocalTime.of(9, 0);
    private static final LocalTime BUSINESS_END = LocalTime.of(17, 0);

    public boolean isBusinessDay(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY;
    }

    /** Business minutes elapsed between two instants (0 if {@code end} is not after {@code start}). */
    public long businessMinutesBetween(Instant start, Instant end) {
        if (!end.isAfter(start)) {
            return 0;
        }
        ZonedDateTime from = start.atZone(ZONE);
        ZonedDateTime to = end.atZone(ZONE);

        long total = 0;
        LocalDate day = from.toLocalDate();
        while (!day.isAfter(to.toLocalDate())) {
            if (isBusinessDay(day)) {
                ZonedDateTime dayStart = ZonedDateTime.of(day, BUSINESS_START, ZONE);
                ZonedDateTime dayEnd = ZonedDateTime.of(day, BUSINESS_END, ZONE);
                ZonedDateTime segmentStart = from.isAfter(dayStart) ? from : dayStart;
                ZonedDateTime segmentEnd = to.isBefore(dayEnd) ? to : dayEnd;
                if (segmentEnd.isAfter(segmentStart)) {
                    total += Duration.between(segmentStart, segmentEnd).toMinutes();
                }
            }
            day = day.plusDays(1);
        }
        return total;
    }

    /** The instant reached after adding {@code minutes} business-minutes to {@code start}. */
    public Instant addBusinessMinutes(Instant start, long minutes) {
        if (minutes <= 0) {
            return start;
        }
        ZonedDateTime cursor = snapIntoBusinessHours(start.atZone(ZONE));
        long remaining = minutes;
        while (remaining > 0) {
            LocalDate day = cursor.toLocalDate();
            ZonedDateTime dayEnd = ZonedDateTime.of(day, BUSINESS_END, ZONE);
            long availableToday = Duration.between(cursor, dayEnd).toMinutes();
            if (remaining <= availableToday) {
                cursor = cursor.plusMinutes(remaining);
                remaining = 0;
            } else {
                remaining -= availableToday;
                cursor = nextBusinessDayStart(day);
            }
        }
        return cursor.toInstant();
    }

    private ZonedDateTime snapIntoBusinessHours(ZonedDateTime zdt) {
        LocalDate day = zdt.toLocalDate();
        if (!isBusinessDay(day)) {
            return nextBusinessDayStart(day.minusDays(1));
        }
        LocalTime time = zdt.toLocalTime();
        if (time.isBefore(BUSINESS_START)) {
            return ZonedDateTime.of(day, BUSINESS_START, ZONE);
        }
        if (!time.isBefore(BUSINESS_END)) {
            return nextBusinessDayStart(day);
        }
        return zdt;
    }

    private ZonedDateTime nextBusinessDayStart(LocalDate afterDay) {
        LocalDate day = afterDay.plusDays(1);
        while (!isBusinessDay(day)) {
            day = day.plusDays(1);
        }
        return ZonedDateTime.of(day, BUSINESS_START, ZONE);
    }
}
