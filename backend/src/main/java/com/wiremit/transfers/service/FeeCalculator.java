package com.wiremit.transfers.service;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Fixed version of the colleague's calculate_fee. What was wrong with the original:
 *  1. Rate was 0.3 (30%) instead of 0.03 (3%).
 *  2. {@code fee == 2} is a comparison, not an assignment, so the minimum was never applied.
 *  3. {@code round(fee)} rounds to whole dollars (e.g. 2.57 -> 3) instead of cents.
 *  4. It used floating point, which can't represent money exactly. We use BigDecimal.
 *  5. No input checks: None/negative amounts gave nonsense.
 */
@Component
public class FeeCalculator {

    static final BigDecimal RATE = new BigDecimal("0.03");
    static final BigDecimal MIN_FEE = new BigDecimal("2.00");

    public BigDecimal calculateFee(BigDecimal amount) {
        if (amount == null) {
            throw new IllegalArgumentException("Amount cannot be null");
        }
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        BigDecimal fee = amount.multiply(RATE).setScale(2, RoundingMode.HALF_UP);
        return fee.max(MIN_FEE);
    }
}
