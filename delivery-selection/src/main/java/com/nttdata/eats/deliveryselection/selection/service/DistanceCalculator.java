package com.nttdata.eats.deliveryselection.selection.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** 緯度経度から配達候補の距離を算出する。 */
final class DistanceCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0088;
    private static final int PERSISTED_SCALE = 3;

    private DistanceCalculator() {
    }

    static double calculateKm(
            double originLat,
            double originLon,
            double destinationLat,
            double destinationLon) {
        validateCoordinates(originLat, originLon);
        validateCoordinates(destinationLat, destinationLon);

        double originLatRadians = Math.toRadians(originLat);
        double destinationLatRadians = Math.toRadians(destinationLat);
        double latitudeDelta = Math.toRadians(destinationLat - originLat);
        double longitudeDelta = Math.toRadians(destinationLon - originLon);

        double haversine = Math.pow(Math.sin(latitudeDelta / 2), 2)
                + Math.cos(originLatRadians)
                * Math.cos(destinationLatRadians)
                * Math.pow(Math.sin(longitudeDelta / 2), 2);
        double normalizedHaversine = Math.max(0, Math.min(1, haversine));
        double centralAngle = 2 * Math.atan2(
                Math.sqrt(normalizedHaversine), Math.sqrt(1 - normalizedHaversine));
        return EARTH_RADIUS_KM * centralAngle;
    }

    static BigDecimal calculateCandidateDistanceKm(
            double courierLat,
            double courierLon,
            double storeLat,
            double storeLon,
            double customerLat,
            double customerLon) {
        double pickupDistanceKm = calculateKm(courierLat, courierLon, storeLat, storeLon);
        double deliveryDistanceKm = calculateKm(storeLat, storeLon, customerLat, customerLon);
        return toPersistedDistance(pickupDistanceKm + deliveryDistanceKm);
    }

    static BigDecimal toPersistedDistance(double distanceKm) {
        if (!Double.isFinite(distanceKm) || distanceKm < 0) {
            throw new IllegalArgumentException("Distance must be a finite, non-negative value.");
        }
        return BigDecimal.valueOf(distanceKm).setScale(PERSISTED_SCALE, RoundingMode.HALF_UP);
    }

    static int calculateTravelSeconds(double distanceKm, double speedKmPerHour) {
        if (!Double.isFinite(distanceKm) || distanceKm < 0) {
            throw new IllegalArgumentException("Distance must be a finite, non-negative value.");
        }
        if (!Double.isFinite(speedKmPerHour) || speedKmPerHour <= 0) {
            throw new IllegalArgumentException("Speed must be a finite, positive value.");
        }
        return (int) Math.ceil(distanceKm / speedKmPerHour * 3600);
    }

    private static void validateCoordinates(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || latitude < -90 || latitude > 90) {
            throw new IllegalArgumentException("Latitude must be between -90 and 90 degrees.");
        }
        if (!Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Longitude must be between -180 and 180 degrees.");
        }
    }
}