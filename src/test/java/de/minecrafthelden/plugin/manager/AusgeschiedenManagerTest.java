package de.minecrafthelden.plugin.manager;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AusgeschiedenManagerTest {

    private static final long SEVEN_DAYS_MS = 7L * 24 * 60 * 60 * 1000;

    @Test
    void parsesSupportedBanDurationUnits() {
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer("7d"));
        assertEquals(12L * 60 * 60 * 1000, AusgeschiedenManager.parseDauer("12h"));
        assertEquals(30L * 60 * 1000, AusgeschiedenManager.parseDauer("30m"));
        assertEquals(45L * 1000, AusgeschiedenManager.parseDauer("45s"));
        assertEquals(60L * 1000, AusgeschiedenManager.parseDauer("60"));
    }

    @Test
    void invalidOrNonPositiveDurationFallsBackToSevenDays() {
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer(null));
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer("0s"));
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer("-1d"));
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer("not-a-duration"));
        assertEquals(SEVEN_DAYS_MS, AusgeschiedenManager.parseDauer("999999999999999999999d"));
    }
}
