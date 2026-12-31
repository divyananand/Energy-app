package com.divyan.api;

import java.util.List;

public record BestHours(String region, int days, double weight, List<HourStat> hours) {}
