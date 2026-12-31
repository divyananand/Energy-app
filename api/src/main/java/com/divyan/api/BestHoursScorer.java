package com.divyan.api;

import java.util.Comparator;
import java.util.List;

public final class BestHoursScorer {

    private BestHoursScorer() {}

    public static List<HourStat> score(List<HourStat> hours, double weight) {
        if (hours.isEmpty()) {
            return List.of();
        }

        double minPrice = hours.stream().mapToDouble(HourStat::avgPrice).min().orElse(0);
        double maxPrice = hours.stream().mapToDouble(HourStat::avgPrice).max().orElse(0);
        double minGreen = hours.stream().mapToDouble(HourStat::avgRenewablePct).min().orElse(0);
        double maxGreen = hours.stream().mapToDouble(HourStat::avgRenewablePct).max().orElse(0);

        return hours.stream()
                .map(h -> {
                    double priceNorm = normalise(h.avgPrice(), minPrice, maxPrice);
                    double greenNorm = normalise(h.avgRenewablePct(), minGreen, maxGreen);
                    double score = weight * (1 - priceNorm) + (1 - weight) * greenNorm;
                    return new HourStat(h.hour(), h.avgPrice(), h.avgRenewablePct(), round(score));
                })
                .sorted(Comparator.comparingDouble(HourStat::score).reversed())
                .toList();
    }

    private static double normalise(double value, double min, double max) {
        if (max == min) {
            return 0.0;
        }
        return (value - min) / (max - min);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
