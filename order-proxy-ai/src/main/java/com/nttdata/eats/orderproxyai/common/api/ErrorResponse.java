package com.nttdata.eats.orderproxyai.common.api;

public record ErrorResponse(String messageId, String status, String error, String timestamp) {}
