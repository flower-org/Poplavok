package com.poplavok.forms;

import org.junit.jupiter.api.Test;

import com.poplavok.api.kucoin.model.response.ImmutableAsset;
import com.poplavok.api.kucoin.model.response.ImmutableAssetDetail;
import com.poplavok.api.kucoin.model.response.ImmutableIsolatedMarginAccountInfo;
import com.poplavok.api.kucoin.model.response.IsolatedMarginAccountInfo;
import com.poplavok.data.utils.SellDownPlanner;

import java.io.File;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SellDownApproximatorTabTest {
    @Test
    void flagsRatioBelowDesignedStart() {
        assertEquals("Debt ratio: 50.00% (< 85%), liquidation at —",
                SellDownApproximatorTab.startState(new BigDecimal("0.5"), null, BigDecimal.ONE));
        assertEquals("Debt ratio: 84.99% (< 85%), liquidation at —",
                SellDownApproximatorTab.startState(new BigDecimal("0.8499"), null, BigDecimal.ONE));
    }

    @Test
    void noFlagAtOrAboveDesignedStart() {
        assertEquals("Debt ratio: 85.00%, liquidation at —",
                SellDownApproximatorTab.startState(new BigDecimal("0.84999"), null, BigDecimal.ONE));
        assertEquals("Debt ratio: 90.00%, liquidation at —",
                SellDownApproximatorTab.startState(new BigDecimal("0.9"), null, BigDecimal.ONE));
    }

    @Test
    void tabTitleFromFileName() {
        assertEquals("Sell-down: LTC-USDT", SellDownApproximatorTab.fileTitle(new File("/tmp/LTC-USDT.def")));
        assertEquals("Sell-down: notes.txt", SellDownApproximatorTab.fileTitle(new File("notes.txt")));
    }

    @Test
    void cantContinueWhenBreakEvenLandsAtOrAboveEndRatio() {
        // Debt 945 against 10 BASE at 100: 94.5%
        SellDownPlanner.BreakEven be = new SellDownPlanner.BreakEven(9, new BigDecimal("100"), new BigDecimal("945"),
                BigDecimal.TEN, BigDecimal.ZERO);
        assertTrue(SellDownApproximatorTab.cantContinue(be, new BigDecimal("0.945")));
        assertFalse(SellDownApproximatorTab.cantContinue(be, new BigDecimal("0.946")));
    }

    @Test
    void breakEvenRatioAndLiquidationPrice() {
        // Debt 900 against 10 BASE at 100: 90%; 95% is hit at 900 / 0.95 / 10 = 94.7368...
        SellDownPlanner.BreakEven be = new SellDownPlanner.BreakEven(5, new BigDecimal("100"), new BigDecimal("900"),
                BigDecimal.TEN, BigDecimal.ZERO);
        assertEquals("90.00%", SellDownApproximatorTab.percent(SellDownApproximatorTab.breakEvenRatio(be)));
        BigDecimal liq = SellDownApproximatorTab.breakEvenLiqPrice(be, new BigDecimal("0.95"));
        assertEquals(new BigDecimal("94.7368"), liq == null ? null : liq.setScale(4, java.math.RoundingMode.DOWN));
    }

    static IsolatedMarginAccountInfo.Asset.AssetDetail detail(String currency, String total, String liability) {
        return ImmutableAssetDetail.builder().currency(currency).totalBalance(new BigDecimal(total))
                .availableBalance(new BigDecimal(total)).liability(new BigDecimal(liability)).build();
    }

    static IsolatedMarginAccountInfo account(String symbol, IsolatedMarginAccountInfo.Asset.AssetDetail base,
                                             IsolatedMarginAccountInfo.Asset.AssetDetail quote) {
        return ImmutableIsolatedMarginAccountInfo.builder().addAssets(
                ImmutableAsset.builder().symbol("BTC-USDT").baseAsset(detail("BTC", "1", "0"))
                        .quoteAsset(detail("USDT", "5", "7")).build(),
                ImmutableAsset.builder().symbol(symbol).baseAsset(base).quoteAsset(quote).build()).build();
    }

    @Test
    void accountValuesFromSymbolsIsolatedAccount() {
        IsolatedMarginAccountInfo info = account("LTC-USDT", detail("LTC", "12.5", "0"),
                detail("USDT", "30.25", "1000.5"));
        assertEquals(new SellDownApproximatorTab.AccountValues(new BigDecimal("1000.5"), new BigDecimal("12.5"),
                new BigDecimal("30.25")), SellDownApproximatorTab.accountValues(info, "LTC-USDT"));
    }

    @Test
    void accountValuesRejectMissingAccountAndShorts() {
        IsolatedMarginAccountInfo info = account("LTC-USDT", detail("LTC", "12.5", "0.1"),
                detail("USDT", "30", "0"));
        assertThrows(IllegalStateException.class, () -> SellDownApproximatorTab.accountValues(info, "ETH-USDT"));
        IllegalStateException shortError = assertThrows(IllegalStateException.class,
                () -> SellDownApproximatorTab.accountValues(info, "LTC-USDT"));
        assertEquals("LTC-USDT owes 0.1 LTC; only longs (debt in USDT) are supported", shortError.getMessage());
    }
}
