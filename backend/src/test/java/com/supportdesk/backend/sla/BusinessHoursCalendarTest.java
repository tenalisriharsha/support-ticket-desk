package com.supportdesk.backend.sla;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Pure-function tests for the fixed Mon-Fri 09:00-17:00 UTC business calendar that every
 * SLA due-date computation depends on. 2026-01-05 is a Monday and 2026-01-09 is the
 * Friday before the following Monday, 2026-01-12.
 */
class BusinessHoursCalendarTest {

    private final BusinessHoursCalendar calendar = new BusinessHoursCalendar();

    private static Instant at(String isoLocalDateTime) {
        return Instant.parse(isoLocalDateTime + "Z");
    }

    // --- isBusinessDay ---

    @Test
    void isBusinessDay_trueForWeekdays() {
        assertThat(calendar.isBusinessDay(LocalDate.parse("2026-01-05"))).isTrue(); // Monday
        assertThat(calendar.isBusinessDay(LocalDate.parse("2026-01-09"))).isTrue(); // Friday
    }

    @Test
    void isBusinessDay_falseForWeekend() {
        assertThat(calendar.isBusinessDay(LocalDate.parse("2026-01-10"))).isFalse(); // Saturday
        assertThat(calendar.isBusinessDay(LocalDate.parse("2026-01-11"))).isFalse(); // Sunday
    }

    // --- businessMinutesBetween ---

    @Test
    void businessMinutesBetween_endNotAfterStart_returnsZero() {
        Instant t = at("2026-01-05T10:00:00");
        assertThat(calendar.businessMinutesBetween(t, t)).isZero();
        assertThat(calendar.businessMinutesBetween(t, t.minusSeconds(60))).isZero();
    }

    @Test
    void businessMinutesBetween_withinSameBusinessDay_countsExactSpan() {
        Instant start = at("2026-01-05T09:00:00");
        Instant end = at("2026-01-05T10:30:00");
        assertThat(calendar.businessMinutesBetween(start, end)).isEqualTo(90);
    }

    @Test
    void businessMinutesBetween_startBeforeOpen_isClippedToOpeningTime() {
        Instant start = at("2026-01-05T07:00:00");
        Instant end = at("2026-01-05T10:00:00");
        assertThat(calendar.businessMinutesBetween(start, end)).isEqualTo(60);
    }

    @Test
    void businessMinutesBetween_endAfterClose_isClippedToClosingTime() {
        Instant start = at("2026-01-05T16:00:00");
        Instant end = at("2026-01-05T18:00:00");
        assertThat(calendar.businessMinutesBetween(start, end)).isEqualTo(60);
    }

    @Test
    void businessMinutesBetween_spanningWeekend_excludesSaturdayAndSunday() {
        Instant start = at("2026-01-09T16:00:00"); // Friday 16:00
        Instant end = at("2026-01-12T10:00:00"); // following Monday 10:00
        // Friday 16:00-17:00 (60) + Monday 09:00-10:00 (60), Sat/Sun contribute nothing.
        assertThat(calendar.businessMinutesBetween(start, end)).isEqualTo(120);
    }

    @Test
    void businessMinutesBetween_entirelyWithinWeekend_isZero() {
        Instant start = at("2026-01-10T10:00:00"); // Saturday
        Instant end = at("2026-01-11T15:00:00"); // Sunday
        assertThat(calendar.businessMinutesBetween(start, end)).isZero();
    }

    // --- addBusinessMinutes ---

    @Test
    void addBusinessMinutes_zeroOrNegative_returnsStartUnchanged() {
        Instant start = at("2026-01-05T10:00:00");
        assertThat(calendar.addBusinessMinutes(start, 0)).isEqualTo(start);
        assertThat(calendar.addBusinessMinutes(start, -5)).isEqualTo(start);
    }

    @Test
    void addBusinessMinutes_withinSameDay_addsDirectly() {
        Instant start = at("2026-01-05T09:00:00");
        assertThat(calendar.addBusinessMinutes(start, 30)).isEqualTo(at("2026-01-05T09:30:00"));
    }

    @Test
    void addBusinessMinutes_exactlyFillingTheDay_landsAtClosingTime() {
        Instant start = at("2026-01-05T09:00:00");
        assertThat(calendar.addBusinessMinutes(start, 480)).isEqualTo(at("2026-01-05T17:00:00"));
    }

    @Test
    void addBusinessMinutes_overflowingTheDay_rollsIntoNextBusinessDay() {
        Instant start = at("2026-01-05T09:00:00"); // Monday
        assertThat(calendar.addBusinessMinutes(start, 481)).isEqualTo(at("2026-01-06T09:01:00"));
    }

    @Test
    void addBusinessMinutes_overflowingFriday_skipsTheWeekend() {
        Instant start = at("2026-01-09T09:00:00"); // Friday
        assertThat(calendar.addBusinessMinutes(start, 481)).isEqualTo(at("2026-01-12T09:01:00")); // Monday
    }

    @Test
    void addBusinessMinutes_startBeforeOpeningTime_snapsToOpeningFirst() {
        Instant start = at("2026-01-05T07:00:00");
        assertThat(calendar.addBusinessMinutes(start, 30)).isEqualTo(at("2026-01-05T09:30:00"));
    }

    @Test
    void addBusinessMinutes_startAfterClosingTime_snapsToNextBusinessDay() {
        Instant start = at("2026-01-05T20:00:00");
        assertThat(calendar.addBusinessMinutes(start, 30)).isEqualTo(at("2026-01-06T09:30:00"));
    }

    @Test
    void addBusinessMinutes_startOnWeekend_snapsToNextMonday() {
        Instant start = at("2026-01-10T10:00:00"); // Saturday
        assertThat(calendar.addBusinessMinutes(start, 30)).isEqualTo(at("2026-01-12T09:30:00"));
    }
}
