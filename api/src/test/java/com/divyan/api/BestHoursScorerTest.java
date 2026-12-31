package com.divyan.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class BestHoursScorerTest {

    @Test
    void cheapAndGreenHourRanksFirst() {
        List<HourStat> hours = List.of(
                new HourStat(12, -10.0, 80.0, 0),
                new HourStat(18, 200.0, 20.0, 0),
                new HourStat(3, 60.0, 40.0, 0)
        );

        List<HourStat> result = BestHoursScorer.score(hours, 0.8);

        assertEquals(12, result.get(0).hour());
        assertEquals(3, result.get(1).hour());
        assertEquals(18, result.get(2).hour());
        assertEquals(1.0, result.get(0).score());
        assertEquals(0.6, result.get(1).score());
    }

    @Test
    void weightZeroPicksGreenestEvenIfExpensive() {
        List<HourStat> hours = List.of(
                new HourStat(1, -50.0, 10.0, 0),
                new HourStat(2, 300.0, 90.0, 0)
        );

        List<HourStat> result = BestHoursScorer.score(hours, 0.0);

        assertEquals(2, result.get(0).hour());
    }

    @Test
    void sameValuesEverywhereDoesNotCrash() {
        List<HourStat> hours = List.of(
                new HourStat(1, 50.0, 50.0, 0),
                new HourStat(2, 50.0, 50.0, 0)
        );

        List<HourStat> result = BestHoursScorer.score(hours, 0.5);

        assertEquals(2, result.size());
    }
}
