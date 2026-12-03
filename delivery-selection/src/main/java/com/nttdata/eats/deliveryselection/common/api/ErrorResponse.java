package com.nttdata.eats.deliveryselection.common.api;

public record ErrorResponse(int status, String errorCode, String messageId, String message, String traceId) {}
