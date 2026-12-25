package dev.school;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class SmallPartsTest {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"0|₹0", "999|₹999", "1000|₹1,000", "120000|₹1,20,000", "12345678|₹1,23,45,678", "-1500|-₹1,500"})
    void amountsAreWrittenTheIndianWay(long amount, String text) {
        assertThat(new Rupees().of(amount)).isEqualTo(text);
    }

    @ParameterizedTest
    @CsvSource({"2026-03-31,2025-04-01", "2026-04-01,2026-04-01", "2026-12-25,2026-04-01"})
    void theSchoolYearStartsInApril(String today, LocalDate start) {
        Clock clock = Clock.fixed(Instant.parse(today + "T10:00:00Z"), ZoneOffset.UTC);
        assertThat(Money.yearStart(clock)).isEqualTo(start);
    }

    @Test
    void goingBackNeverLeavesThisWebsite() {
        assertThat(PageBasics.previousPage("https://evil.example/office?x=1")).isEqualTo("/office?x=1");
        assertThat(PageBasics.previousPage("https://evil.example//other.example")).isEqualTo("/");
        assertThat(PageBasics.previousPage("not a page")).isEqualTo("/");
        assertThat(PageBasics.previousPage(null)).isEqualTo("/");
    }
}
