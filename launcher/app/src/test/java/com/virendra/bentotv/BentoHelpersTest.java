package com.virendra.bentotv;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BentoHelpersTest {
    @Test public void accountGreetingExtractsFirstNameCleanly() {
        assertEquals("Virendra", AccountGreeting.formatAccountName("virendra.prajapati@gmail.com"));
        assertEquals("Alex", AccountGreeting.formatAccountName("alex_99@example.com"));
        assertEquals("Priya", AccountGreeting.formatAccountName("Priya"));
        assertEquals("", AccountGreeting.formatAccountName("   "));
        assertEquals("", AccountGreeting.formatAccountName(null));
    }

    @Test public void weatherConditionMapsWmoCodes() {
        assertEquals("Clear", WeatherService.wmoCondition(0));
        assertEquals("Partly Cloudy", WeatherService.wmoCondition(2));
        assertEquals("Cloudy", WeatherService.wmoCondition(3));
        assertEquals("Rain", WeatherService.wmoCondition(61));
        assertEquals("Storm", WeatherService.wmoCondition(95));
    }
}
