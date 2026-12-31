package com.divyan.api;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PriceController {

    private static final ZoneId MELBOURNE = ZoneId.of("Australia/Melbourne");

    private final PriceRepository repo;

    public PriceController(PriceRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/regions")
    public List<String> regions() {
        return repo.regions();
    }

    @GetMapping("/prices/latest")
    public LatestPrice latest(@RequestParam String region) {
        checkRegion(region);
        return repo.latest(region)
                .orElseThrow(() -> new NotFoundException("No prices found for " + region));
    }

    @GetMapping("/prices")
    public PriceRange range(
            @RequestParam String region,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        checkRegion(region);
        if (!to.isAfter(from)) {
            throw new IllegalArgumentException("'to' must be after 'from'");
        }
        if (ChronoUnit.DAYS.between(from, to) > 7) {
            throw new IllegalArgumentException("Range must be 7 days or less");
        }

        OffsetDateTime start = from.atStartOfDay(MELBOURNE).toOffsetDateTime();
        OffsetDateTime end = to.atStartOfDay(MELBOURNE).toOffsetDateTime();
        return new PriceRange(region, start, end, repo.range(region, start, end));
    }

    @GetMapping("/best-hours")
    public BestHours bestHours(
            @RequestParam String region,
            @RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "0.8") double weight) {

        checkRegion(region);
        if (days < 1 || days > 90) {
            throw new IllegalArgumentException("days must be between 1 and 90");
        }
        if (weight < 0 || weight > 1) {
            throw new IllegalArgumentException("weight must be between 0 and 1");
        }

        List<HourStat> scored = BestHoursScorer.score(repo.hourlyAverages(region, days), weight);
        return new BestHours(region, days, weight, scored);
    }

    private void checkRegion(String region) {
        List<String> valid = repo.regions();
        if (!valid.contains(region)) {
            throw new IllegalArgumentException("region must be one of " + valid);
        }
    }
}
