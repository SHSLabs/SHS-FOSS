package de.baumann.browser.unit;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BrowserUnitTest {
    @Test public void noAiIsTheDefaultAndFallbackForUnknownEngines() {
        assertEquals("https://noai.duckduckgo.com/?q=", BrowserUnit.searchPrefix("11"));
        assertEquals("https://noai.duckduckgo.com/?q=", BrowserUnit.searchPrefix("invalid"));
    }

    @Test public void existingEngineSelectionsKeepTheirMeaning() {
        assertEquals("https://startpage.com/do/search?query=", BrowserUnit.searchPrefix("0"));
        assertEquals("https://duckduckgo.com/?q=", BrowserUnit.searchPrefix("4"));
        assertEquals("https://www.mojeek.com/search?q=", BrowserUnit.searchPrefix("10"));
    }
}
