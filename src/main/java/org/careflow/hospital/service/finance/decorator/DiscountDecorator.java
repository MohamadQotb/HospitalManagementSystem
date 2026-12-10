package org.careflow.hospital.service.finance.decorator;

import org.careflow.hospital.exception.InvalidOperationException;

public class DiscountDecorator extends BillDecorator {
    public enum DiscountType {
        FIXED_AMOUNT,
        PERCENTAGE
    }

    private final double discountValue;
    private final DiscountType discountType;
    private final String reason;

    public DiscountDecorator(Billable wrappedBill, double discountAmount) {
        this(wrappedBill, discountAmount, DiscountType.FIXED_AMOUNT, "Discount");
    }

    public DiscountDecorator(Billable wrappedBill, double discountAmount, String reason) {
        this(wrappedBill, discountAmount, DiscountType.FIXED_AMOUNT, reason);
    }

    public DiscountDecorator(Billable wrappedBill, double discountValue, DiscountType discountType) {
        this(wrappedBill, discountValue, discountType, "Discount");
    }

    public DiscountDecorator(Billable wrappedBill, double discountValue, DiscountType discountType, String reason) {
        super(wrappedBill);
        if (discountType == null) {
            throw new InvalidOperationException("Discount type cannot be null.");
        }
        if (Double.isNaN(discountValue) || discountValue < 0) {
            throw new InvalidOperationException("Discount value cannot be negative.");
        }
        if (discountType == DiscountType.PERCENTAGE && discountValue > 100.0) {
            throw new InvalidOperationException("Percentage discount cannot exceed 100%.");
        }
        this.discountValue = discountValue;
        this.discountType = discountType;
        this.reason = (reason == null || reason.isBlank()) ? "Discount" : reason;
    }

    public static DiscountDecorator fixedAmount(Billable wrappedBill, double amount) {
        return new DiscountDecorator(wrappedBill, amount, DiscountType.FIXED_AMOUNT);
    }

    public static DiscountDecorator percentage(Billable wrappedBill, double percentage) {
        return new DiscountDecorator(wrappedBill, percentage, DiscountType.PERCENTAGE);
    }

    @Override
    public double calculateTotal() {
        double currentTotal = super.calculateTotal();
        double discount = computeDiscount(currentTotal);
        return Math.max(0.0, currentTotal - discount);
    }

    public double getDiscountAmount() {
        double currentTotal = super.calculateTotal();
        return Math.min(currentTotal, computeDiscount(currentTotal));
    }

    public double getDiscountValue() {
        return discountValue;
    }

    public DiscountType getDiscountType() {
        return discountType;
    }

    public String getReason() {
        return reason;
    }

    private double computeDiscount(double baseAmount) {
        return switch (discountType) {
            case FIXED_AMOUNT -> discountValue;
            case PERCENTAGE -> baseAmount * (discountValue / 100.0);
        };
    }
}
