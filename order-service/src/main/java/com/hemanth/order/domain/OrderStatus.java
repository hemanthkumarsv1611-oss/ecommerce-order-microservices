package com.hemanth.order.domain;

public enum OrderStatus {
    /** All items were found and their stock reserved. */
    CONFIRMED,
    /** An item was unknown or out of stock; any stock already reserved was released. */
    REJECTED,
    /** Cancelled by the customer after confirmation; stock was released. */
    CANCELLED
}
