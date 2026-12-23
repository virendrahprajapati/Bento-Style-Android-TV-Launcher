package com.virendra.bentotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** Pure JVM tests for JustWatch India provider mapping, genre names, and MediaItem formatting. */
public class MediaRepositoryTest {
    @Test public void indiaOttPackagesMapCorrectly() {
        assertEquals("com.netflix.ninja", MediaRepository.providerPackage("nfx"));
        assertEquals("com.amazon.amazonvideo.livingroom", MediaRepository.providerPackage("prv"));
        assertEquals("in.startv.hotstar", MediaRepository.providerPackage("jhs"));
        assertEquals("com.sonyliv", MediaRepository.providerPackage("snl"));
        assertEquals("com.graymatrix.did", MediaRepository.providerPackage("zee"));
    }

    @Test public void ottLabelsAndPriorityAreConsistent() {
        assertEquals("NETFLIX", MediaRepository.providerLabel("nfx", "Netflix"));
        assertEquals("PRIME VIDEO", MediaRepository.providerLabel("prv", "Amazon Prime Video"));
        assertEquals("JIOHOTSTAR", MediaRepository.providerLabel("jhs", "JioHotstar"));
        assertEquals("SONYLIV", MediaRepository.providerLabel("snl", "Sony Liv"));
        assertEquals("ZEE5", MediaRepository.providerLabel("zee", "Zee5"));
        assertTrue(MediaRepository.providerPriority("nfx") < MediaRepository.providerPriority("zee"));
        assertEquals(99, MediaRepository.providerPriority("unknown"));
    }

    @Test public void genreFallbackNamesResolve() {
        assertEquals("Crime", TasteStore.fallbackGenreName("crm"));
        assertEquals("Comedy", TasteStore.fallbackGenreName("cmy"));
        assertEquals("Thriller", TasteStore.fallbackGenreName("trl"));
        assertEquals("Sci-Fi", TasteStore.fallbackGenreName("scf"));
    }

    @Test public void mediaItemFormatsMetaLineAndRating() {
        MediaItem item = new MediaItem(
                "ts1", "SHOW", "Delhi Crime", 2019, "Police investigation drama",
                8.4, Arrays.asList("crm", "drm"), "Crime",
                "https://images.justwatch.com/poster/1/s332/x.jpg",
                "https://images.justwatch.com/poster/1/s592/x.jpg",
                "nfx", "NETFLIX", "com.netflix.ninja", 0xFFE50914, "", ""
        );
        assertEquals("2019  ·  Crime  ·  ★ 8.4 IMDb", item.metaLine());
        assertEquals("★ 8.4", item.shortRating());
    }
}
