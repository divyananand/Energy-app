package com.divyan.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record LatestPrice(String region, OffsetDateTime time, BigDecimal price, Double demand) {}
