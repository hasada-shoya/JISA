package com.nttdata.eats.deliveryapp.common.api;

public record ErrorResponse(String messageId, String message, String traceId) {}
