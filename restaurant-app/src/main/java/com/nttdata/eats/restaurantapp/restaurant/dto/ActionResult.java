package com.nttdata.eats.restaurantapp.restaurant.dto;

/**
 * 操作結果 DTO。
 */
public record ActionResult(
	String messageId,
	String message,
	String orderId,
	String restaurantId,
	String newStatus,
	String timestamp,
	Integer estimatedCookingMinutes) {

	public ActionResult(
		String messageId,
		String message,
		String orderId,
		String restaurantId,
		String newStatus,
		String timestamp) {
		this(messageId, message, orderId, restaurantId, newStatus, timestamp, null);
	}
}
