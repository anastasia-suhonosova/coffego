package ru.coffeego;
import org.junit.Test;
import static org.junit.Assert.*;
import ru.coffeego.domain.Receipt;

public class ReceiptTest {
    @Test public void extrasChangePrice() { assertEquals(325,Receipt.price(190,2,1,1)); }
    @Test public void discountCannotExceedSubtotal() { assertEquals(190,Receipt.used(190,340,true)); }
    @Test public void discountCannotExceedWallet() { assertEquals(340,Receipt.used(500,340,true)); }
    @Test public void purchaseWithoutDiscount() { assertEquals(0,Receipt.used(500,340,false)); }
    @Test public void tierBoundaries() {
        assertEquals(3,Receipt.rate(199)); assertEquals(5,Receipt.rate(200));
        assertEquals(5,Receipt.rate(499)); assertEquals(10,Receipt.rate(500));
    }
    @Test public void rewardIsRoundedDown() { assertEquals(9,Receipt.reward(190,340)); }
    @Test public void noRewardForFreeOrder() { assertEquals(0,Receipt.reward(0,340)); }
}
