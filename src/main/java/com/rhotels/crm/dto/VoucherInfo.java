package com.rhotels.crm.dto;

import java.util.List;

/** Thông tin 1 voucher */
public record VoucherInfo(
    String voucherCode,
    int discountPercent,
    String expiryDate
) {}
