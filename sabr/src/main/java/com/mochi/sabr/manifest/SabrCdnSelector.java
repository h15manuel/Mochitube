package com.mochi.sabr.manifest;

import androidx.annotation.Nullable;

import com.mochi.sabr.GoogleVideoHosts;

import java.util.ArrayList;
import java.util.List;

/**
 * Selects the host of a signed SABR URL: the one given, then the fallback host the YouTube app switches to
 * (see GoogleVideoHosts#toFallbackUrl). Never the redirector: SABR requests are POSTs, which a redirect turns into GETs.
 */
final class SabrCdnSelector {
    private final List<String> candidateUrls = new ArrayList<>();
    private int selectedIndex;

    public SabrCdnSelector(@Nullable String initialUrl) {
        if (initialUrl == null) {
            return;
        }

        candidateUrls.add(initialUrl);

        String fallbackUrl = GoogleVideoHosts.toFallbackUrl(initialUrl);

        if (fallbackUrl != null) {
            candidateUrls.add(fallbackUrl);
        }

        skipFailedNetworks();
    }

    public synchronized @Nullable String getCurrentUrl() {
        return candidateUrls.isEmpty() ? null : candidateUrls.get(selectedIndex);
    }

    /**
     * Advances after a failure on the current network. If another track already
     * advanced, a stale failure from an earlier network remains retryable.
     */
    public synchronized boolean maybeAdvance(@Nullable String failedUrl) {
        int failedIndex = findCandidateIndex(failedUrl);

        if (failedIndex < 0 || failedIndex > selectedIndex) {
            return false;
        }

        if (failedIndex < selectedIndex) {
            return true;
        }

        GoogleVideoHosts.markNetworkFailed(failedUrl);

        if (selectedIndex + 1 >= candidateUrls.size()) {
            // The last one failed too: with every host failed, the next selection starts again from the first (see
            // skipFailedNetworks). Before, the first stayed skipped for half an hour, and the next playbacks went to the one that
            // failed last (AWHPECZK).
            forgetFailuresIfAllFailed();
            return false;
        }

        selectedIndex++;
        return true;
    }

    /** Whether the URL's host is one of the signed URL's, not one a redirect sent a stream to */
    public synchronized boolean isCandidate(@Nullable String url) {
        return findCandidateIndex(url) >= 0;
    }

    /**
     * Where a stream goes on from a host a redirect sent it to that stopped answering (as SmartTube 33.07 does). Before, the stream stayed
     * there: #maybeAdvance knows only the signed URL's hosts, and the same host was asked again and again. The redirect's own other host
     * first, when it's another network that hasn't failed; else the signed URL's.
     *
     * @return null when the failed host is the signed URL's or isn't a media server's
     */
    public synchronized @Nullable String leaveRedirectTarget(@Nullable String failedUrl) {
        String failed = GoogleVideoHosts.getNetwork(failedUrl);

        if (candidateUrls.isEmpty() || failed == null || findCandidateIndex(failedUrl) >= 0) {
            return null;
        }

        GoogleVideoHosts.markNetworkFailed(failedUrl);
        String fallbackUrl = GoogleVideoHosts.toFallbackUrl(failedUrl);
        String fallback = GoogleVideoHosts.getNetwork(fallbackUrl);

        if (fallback != null && !fallback.equals(failed) && !GoogleVideoHosts.isNetworkFailed(fallbackUrl)) {
            return fallbackUrl;
        }

        if (failed.equals(GoogleVideoHosts.getNetwork(candidateUrls.get(selectedIndex))) && selectedIndex + 1 < candidateUrls.size()) {
            selectedIndex++;
        }

        return candidateUrls.get(selectedIndex);
    }

    private void skipFailedNetworks() {
        // Every host failed lately (e.g. the DASH requests' marks): the first one again
        if (forgetFailuresIfAllFailed()) {
            return;
        }

        // Keep the last candidate as a fallback even if it failed too.
        while (selectedIndex + 1 < candidateUrls.size()
                && GoogleVideoHosts.isNetworkFailed(candidateUrls.get(selectedIndex))) {
            selectedIndex++;
        }
    }

    /**
     * @return whether every host had failed: none is skipped then
     */
    private boolean forgetFailuresIfAllFailed() {
        for (String url : candidateUrls) {
            if (!GoogleVideoHosts.isNetworkFailed(url)) {
                return false;
            }
        }

        for (String url : candidateUrls) {
            GoogleVideoHosts.clearNetworkFailed(url);
        }

        return true;
    }

    private int findCandidateIndex(@Nullable String url) {
        String failedHost = GoogleVideoHosts.getHost(url);

        if (failedHost == null) {
            return -1;
        }

        for (int i = 0; i < candidateUrls.size(); i++) {
            String candidateHost = GoogleVideoHosts.getHost(candidateUrls.get(i));

            if (candidateHost != null && candidateHost.equalsIgnoreCase(failedHost)) {
                return i;
            }
        }

        return -1;
    }
}
