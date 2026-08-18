package com.rhotels.crm.dto;

/** Kết quả trả về từ Tool applyVoucherToInvoice */
public record ApplyVoucherResponse(
    boolean isSuccess,
    String message,
    double originalPrice,
    double discountedPrice
) {}
