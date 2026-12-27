package com.bankingsystem.card.issuing;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * The card service's own settings: the fixed rates a demo payment is valued at, and the zone the
 * daily, weekly and monthly limits are counted in. The rates are demo values, not a market feed,
 * and the card screen labels them as such.
 */
@Component
@ConfigurationProperties(prefix = "banking.card")
public class CardSettings {

    private Map<String, BigDecimal> rates = new LinkedHashMap<>();

    private String zone = "Africa/Cairo";

    public Map<String, BigDecimal> getRates() {
        return rates;
    }

    public void setRates(Map<String, BigDecimal> rates) {
        this.rates = rates == null ? new LinkedHashMap<>() : rates;
    }

    public String getZone() {
        return zone;
    }

    public void setZone(String zone) {
        this.zone = zone;
    }

    public ZoneId zone() {
        return ZoneId.of(zone);
    }

    /** The rate for a currency, or null when this bank has none. Matching ignores case. */
    public BigDecimal rateFor(String currency) {
        if (currency == null) {
            return null;
        }
        String wanted = currency.trim();
        for (Map.Entry<String, BigDecimal> entry : rates.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(wanted)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public boolean isAccountCurrency(String currency) {
        BigDecimal rate = rateFor(currency);
        return rate != null && rate.compareTo(BigDecimal.ONE) == 0;
    }
}
