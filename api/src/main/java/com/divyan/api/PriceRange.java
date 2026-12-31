package com.divyan.api;

import java.time.OffsetDateTime;
import java.util.List;

public record PriceRange(String region, OffsetDateTime from, OffsetDateTime to, List<PricePoint> points) {}
