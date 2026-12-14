package ru.coffeego.domain;
public final class Receipt {
    private Receipt() {}
    public static int price(int base, int size, int milk, int syrup) {
        return base + size * 40 + (milk == 0 ? 0 : 35) + (syrup == 0 ? 0 : 20);
    }

    public static int rate(int earned) {
        if (earned >= 500) return 10;
        if (earned >= 200) return 5;
        return 3;
    }

    public static int used(int subtotal, int balance, boolean redeem) {
        return redeem ? Math.min(subtotal, balance) : 0;
    }

    public static int reward(int paid, int earned) {
        return paid * rate(earned) / 100;
    }
}
