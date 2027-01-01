package org.swiftlauncher.core;

import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class CoreTest {
    @Test public void convertsMetersPerSecond() {
        assertEquals(0, Drive.speed(0, 0, false));
        assertEquals(50, Drive.speed(13.889f, 1000, false));
        assertEquals(80, Drive.speed(22.222f, 4999, false));
        assertEquals(216, Drive.speed(60, 1, false));
    }

    @Test public void unavailableIsNotZero() {
        assertEquals(-1, Drive.speed(10, 5000, false));
        assertEquals(-1, Drive.speed(10, -1, false));
        assertEquals(-1, Drive.speed(Float.NaN, 0, false));
        assertEquals(-1, Drive.speed(-1, 0, false));
    }

    @Test public void volumeBounds() {
        assertEquals(0, Drive.volume(-5, 15));
        assertEquals(10, Drive.volume(10, 15));
        assertEquals(15, Drive.volume(99, 15));
    }

    @Test public void coordinatesAreBounded() {
        assertTrue(Weather.valid("-90,180"));
        for (String bad : new String[]{"", "NaN,1", "90,181", "91,1", "1,2,", "1,2&bad"})
            assertFalse(bad, Weather.valid(bad));
    }

    @Test public void retryHasBackoff() {
        assertFalse(Drive.refresh(59999, true));
        assertTrue(Drive.refresh(60000, true));
        assertFalse(Drive.refresh(899999, false));
        assertTrue(Drive.refresh(900000, false));
    }

    @Test public void partialWeatherAndAqi() throws Exception {
        JSONObject data = new JSONObject().put("location", "0,0").put("time", 10000)
                .put("current", new JSONObject().put("temperature_2m", 0).put("weather_code", 61));
        Weather.Report result = new Weather.Report(data);
        assertEquals(-1, result.aqi);
        assertTrue(result.condition().contains("Rain"));
        assertEquals("Good", new Weather.Report(data.put("aqi", 50)).category());
        assertEquals("Moderate", new Weather.Report(data.put("aqi", 51)).category());
        assertEquals("Hazardous", new Weather.Report(data.put("aqi", 301)).category());
    }

    @Test(expected=JSONException.class) public void rejectsBrokenCache() throws Exception {
        new Weather.Report(new JSONObject());
    }
}
