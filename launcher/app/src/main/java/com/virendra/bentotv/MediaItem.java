package com.virendra.bentotv;

import java.util.Collections;
import java.util.List;

/** A movie or web series fetched from JustWatch India (zero API key). */
public final class MediaItem {
    public final String id;
    public final String objectType;     // "MOVIE" or "SHOW"
    public final String title;
    public final int year;
    public final String overview;
    public final double imdbScore;      // 0 when unavailable
    public final List<String> genreCodes;
    public final String primaryGenre;
    public final String posterUrl;      // s332 / carousel size
    public final String posterLargeUrl; // s592 / Swipe deck size
    public final String providerShort;  // "nfx", "prv", "jhs", "snl", "zee"
    public final String providerName;   // "NETFLIX", "PRIME VIDEO", etc.
    public final String providerPkg;    // Android TV package name
    public final int providerColor;     // Badge background ARGB
    public final String deeplinkUrl;    // intent:// deep link from JustWatch ANDROID_TV
    public final String webUrl;         // Fallback web URL

    public MediaItem(String id, String objectType, String title, int year, String overview,
                     double imdbScore, List<String> genreCodes, String primaryGenre,
                     String posterUrl, String posterLargeUrl, String providerShort,
                     String providerName, String providerPkg, int providerColor,
                     String deeplinkUrl, String webUrl) {
        this.id = id != null ? id : "";
        this.objectType = objectType != null ? objectType : "MOVIE";
        this.title = title != null ? title : "";
        this.year = year;
        this.overview = overview != null ? overview : "";
        this.imdbScore = imdbScore;
        this.genreCodes = genreCodes != null ? genreCodes : Collections.emptyList();
        this.primaryGenre = primaryGenre != null ? primaryGenre : "";
        this.posterUrl = posterUrl != null ? posterUrl : "";
        this.posterLargeUrl = posterLargeUrl != null ? posterLargeUrl : "";
        this.providerShort = providerShort != null ? providerShort : "";
        this.providerName = providerName != null ? providerName : "";
        this.providerPkg = providerPkg != null ? providerPkg : "";
        this.providerColor = providerColor;
        this.deeplinkUrl = deeplinkUrl;
        this.webUrl = webUrl;
    }

    public String metaLine() {
        StringBuilder sb = new StringBuilder();
        if (year > 0) sb.append(year);
        if (!primaryGenre.isEmpty()) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append(primaryGenre);
        }
        if (imdbScore > 0.0) {
            if (sb.length() > 0) sb.append("  ·  ");
            sb.append("★ ").append(String.format(java.util.Locale.US, "%.1f", imdbScore)).append(" IMDb");
        }
        return sb.toString();
    }

    public String shortRating() {
        return imdbScore > 0.0 ? String.format(java.util.Locale.US, "★ %.1f", imdbScore) : "";
    }
}
