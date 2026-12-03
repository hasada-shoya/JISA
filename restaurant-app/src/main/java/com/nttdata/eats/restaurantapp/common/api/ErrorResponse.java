package com.nttdata.eats.restaurantapp.common.api;

public record ErrorResponse(String messageId, String message, String traceId) {}
