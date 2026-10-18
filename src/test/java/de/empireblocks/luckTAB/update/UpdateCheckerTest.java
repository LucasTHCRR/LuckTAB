package de.empireblocks.luckTAB.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.logging.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class UpdateCheckerTest {

    // Shaped like the Modrinth response: newest upload first, which is not the same as the
    // highest version.
    private static final String VERSIONS = """
            [
              {"version_number": "2.7-RELEASE", "version_type": "release"},
              {"version_number": "2.10-BETA", "version_type": "beta"},
              {"version_number": "2.6-BETA", "version_type": "beta"},
              {"version_number": "2.9-RELEASE", "version_type": "release"},
              {"version_number": "2.5-RELEASE", "version_type": "release"}
            ]
            """;

    private static JsonArray versions() {
        return JsonParser.parseString(VERSIONS).getAsJsonArray();
    }

    private static String newestFor(String running) {
        return new UpdateChecker(running, Logger.getAnonymousLogger()).newest(versions());
    }

    @Test
    void numbersCompareAsNumbers() {
        assertTrue(UpdateChecker.compare("2.10-RELEASE", "2.9-RELEASE") > 0);
        assertTrue(UpdateChecker.compare("2.7.1-RELEASE", "2.7-RELEASE") > 0);
        assertTrue(UpdateChecker.compare("2.7-RELEASE", "2.8-RELEASE") < 0);
        assertEquals(0, UpdateChecker.compare("2.8-BETA", "2.8-RELEASE"));
        assertEquals(0, UpdateChecker.compare("2.8", "2.8.0"));
    }

    @Test
    void releaseBuildIsOnlyOfferedReleases() {
        assertEquals("2.9-RELEASE", newestFor("2.8-RELEASE"));
    }

    @Test
    void betaBuildIsOfferedBetasToo() {
        assertEquals("2.10-BETA", newestFor("2.6-BETA"));
    }

    @Test
    void newerBuildIsNotToldToDowngrade() {
        // 2.8 used to see "New version available: 2.7-RELEASE" because the first entry was
        // taken and compared by string.
        JsonArray list = JsonParser.parseString(
                "[{\"version_number\": \"2.7-RELEASE\", \"version_type\": \"release\"}]").getAsJsonArray();
        UpdateChecker checker = new UpdateChecker("2.8-RELEASE", Logger.getAnonymousLogger());
        String newest = checker.newest(list);
        assertEquals("2.7-RELEASE", newest);
        assertTrue(UpdateChecker.compare(newest, "2.8-RELEASE") < 0);
    }

    @Test
    void emptyListOffersNothing() {
        assertNull(new UpdateChecker("2.8-RELEASE", Logger.getAnonymousLogger()).newest(new JsonArray()));
    }
}
