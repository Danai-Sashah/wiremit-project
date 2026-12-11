package com.wiremit.transfers.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FeeCalculatorTest {

    private final FeeCalculator calculator = new FeeCalculator();

    // The exact cases from the brief
    @ParameterizedTest(name = "fee for {0} is {1}")
    @CsvSource({
            "10.00,   2.00",
            "50.00,   2.00",
            "66.67,   2.00",
            "100.00,  3.00",
            "1000.00, 30.00"
    })
    void matchesExpectedResultsFromBrief(String amount, String expectedFee) {
        assertEquals(new BigDecimal(expectedFee), calculator.calculateFee(new BigDecimal(amount)));
    }

    // Extra cases that would have caught the original bugs
    @ParameterizedTest(name = "fee for {0} is {1}")
    @CsvSource({
            "66.66,  2.00",   // 1.9998 -> minimum applies
            "66.68,  2.00",   // 2.0004 -> rounds to 2.00
            "85.50,  2.57",   // 2.565 rounds half-up to cents, not to whole dollars
            "320.50, 9.62",   // 9.615 -> 9.62
            "999.99, 30.00"   // 29.9997 -> 30.00
    })
    void roundsToCentsAndAppliesMinimum(String amount, String expectedFee) {
        assertEquals(new BigDecimal(expectedFee), calculator.calculateFee(new BigDecimal(amount)));
    }

    @Test
    void feeAlwaysHasTwoDecimalPlaces() {
        assertEquals(2, calculator.calculateFee(new BigDecimal("100")).scale());
        assertEquals(2, calculator.calculateFee(new BigDecimal("10")).scale());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-5.00"})
    void rejectsZeroAndNegativeAmounts(String amount) {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateFee(new BigDecimal(amount)));
    }

    @Test
    void rejectsNull() {
        assertThrows(IllegalArgumentException.class, () -> calculator.calculateFee(null));
    }
}
