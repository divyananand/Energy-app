package com.divyan.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PricePoint(OffsetDateTime time, BigDecimal price, Double demand, Double renewablePct) {}
