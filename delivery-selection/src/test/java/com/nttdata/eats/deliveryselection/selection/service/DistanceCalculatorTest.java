package com.nttdata.eats.deliveryselection.selection.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DistanceCalculatorTest {

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-001: should_returnZero_when_sameCoordinatesAreSpecified")
    void should_returnZero_when_sameCoordinatesAreSpecified() {
        double distanceKm = DistanceCalculator.calculateKm(35.681236, 139.767125, 35.681236, 139.767125);

        assertThat(distanceKm).isZero();
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-002: should_calculateGreatCircleDistance_when_validCoordinatesAreSpecified")
    void should_calculateGreatCircleDistance_when_validCoordinatesAreSpecified() {
        double distanceKm = DistanceCalculator.calculateKm(0, 0, 0, 1);

        assertThat(distanceKm).isCloseTo(111.195, within(0.001));
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-003: should_calculateAntipodalDistance_when_coordinatesAreValid")
    void should_calculateAntipodalDistance_when_coordinatesAreValid() {
        double distanceKm = DistanceCalculator.calculateKm(0, 0, 0, 180);

        assertThat(distanceKm).isCloseTo(20015.114, within(0.001));
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-004: should_roundAfterSummingPickupAndDeliveryDistances")
    void should_roundAfterSummingPickupAndDeliveryDistances_when_candidateDistanceIsCalculated() {
        double pickupDistance = DistanceCalculator.calculateKm(0, 0, 0, 1);
        double deliveryDistance = DistanceCalculator.calculateKm(0, 1, 1, 1);
        double directDistance = DistanceCalculator.calculateKm(0, 0, 1, 1);
        BigDecimal candidateDistance = DistanceCalculator.calculateCandidateDistanceKm(
            0, 0, 0, 1, 1, 1);

        assertThat(pickupDistance).isCloseTo(111.195, within(0.001));
        assertThat(deliveryDistance).isCloseTo(111.195, within(0.001));
        assertThat(candidateDistance).isEqualByComparingTo("222.390");
        assertThat(candidateDistance.doubleValue()).isGreaterThan(directDistance);
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-005: should_roundHalfUpToThreeDecimals_when_distanceIsPersisted")
    void should_roundHalfUpToThreeDecimals_when_distanceIsPersisted() {
        BigDecimal persistedDistance = DistanceCalculator.toPersistedDistance(1.2345);

        assertThat(persistedDistance).isEqualByComparingTo("1.235");
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-006: should_rejectCoordinates_when_latitudeIsOutOfRange")
    void should_rejectCoordinates_when_latitudeIsOutOfRange() {
        assertThatThrownBy(() -> DistanceCalculator.calculateKm(90.001, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Latitude");
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-007: should_rejectCoordinates_when_longitudeIsOutOfRange")
    void should_rejectCoordinates_when_longitudeIsOutOfRange() {
        assertThatThrownBy(() -> DistanceCalculator.calculateKm(0, -180.001, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Longitude");
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-008: should_rejectCoordinates_when_coordinateIsNotFinite")
    void should_rejectCoordinates_when_coordinateIsNotFinite() {
        assertThatThrownBy(() -> DistanceCalculator.calculateKm(Double.NaN, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Latitude");
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-009: should_convertDistanceToSeconds_when_commonSpeedIsSpecified")
    void should_convertDistanceToSeconds_when_commonSpeedIsSpecified() {
        assertThat(DistanceCalculator.calculateTravelSeconds(1.0, 20.0)).isEqualTo(180);
        assertThat(DistanceCalculator.calculateTravelSeconds(0.001, 20.0)).isEqualTo(1);
        assertThat(DistanceCalculator.calculateTravelSeconds(0.0, 20.0)).isZero();
    }

    @Test
    @DisplayName("UT-REQ-010-DS-CALC-010: should_rejectSpeed_when_speedIsNotPositive")
    void should_rejectSpeed_when_speedIsNotPositive() {
        assertThatThrownBy(() -> DistanceCalculator.calculateTravelSeconds(1.0, 0.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Speed");
    }

    private static org.assertj.core.data.Offset<Double> within(double value) {
        return org.assertj.core.data.Offset.offset(value);
    }
}