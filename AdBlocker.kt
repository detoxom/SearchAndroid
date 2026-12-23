package com.searchbrowser.android.engine

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Network-level ad & tracker blocker executed inside WebViewClient.shouldInterceptRequest.
 * Stops third-party ad networks and telemetry before a single byte loads.
 */
object AdBlocker {

    private val blockedDomains: HashSet<String> = hashSetOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "amazon-adsystem.com",
        "adnxs.com",
        "adsrvr.org",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "casalemedia.com",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "zedo.com",
        "adroll.com",
        "bidswitch.net",
        "lijit.com",
        "sharethrough.com",
        "indexww.com",
        "3lift.com",
        "triplelift.com",
        "smartadserver.com",
        "media.net",
        "yieldmo.com",
        "teads.tv",
        "spotxchange.com",
        "moatads.com",
        "doubleverify.com",
        "adsafeprotected.com",
        "serving-sys.com",
        "flashtalking.com",
        "adform.net",
        "mathtag.com",
        "turn.com",
        "tapad.com",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "exelator.com",
        "rlcdn.com",
        "contextweb.com",
        "sonobi.com",
        "gumgum.com",
        "kargo.com",
        "inmobi.com",
        "applovin.com",
        "unityads.unity3d.com",
        "vungle.com",
        "ironsrc.com",
        "chartboost.com",
        "mopub.com",
        "adcolony.com",
        "fyber.com",
        "smaato.net",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "trafficjunky.net",
        "adsterra.com",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        "analytics.google.com",
        "connect.facebook.net",
        "pixel.facebook.com",
        "an.facebook.com",
        "ads.twitter.com",
        "analytics.twitter.com",
        "static.ads-twitter.com",
        "ads.linkedin.com",
        "px.ads.linkedin.com",
        "snap.licdn.com",
        "analytics.tiktok.com",
        "ads.tiktok.com",
        "ads.pinterest.com",
        "ct.pinterest.com",
        "bat.bing.com",
        "clarity.ms",
        "scorecardresearch.com",
        "quantserve.com",
        "quantcount.com",
        "hotjar.com",
        "hotjar.io",
        "fullstory.com",
        "logrocket.com",
        "mouseflow.com",
        "crazyegg.com",
        "luckyorange.com",
        "mixpanel.com",
        "segment.io",
        "segment.com",
        "amplitude.com",
        "heapanalytics.com",
        "pendo.io",
        "kissmetrics.com",
        "chartbeat.com",
        "chartbeat.net",
        "parsely.com",
        "newrelic.com",
        "nr-data.net",
        "omtrdc.net",
        "2o7.net",
        "branch.io",
        "app.link",
        "adjust.com",
        "appsflyer.com",
        "kochava.com",
        "singular.net",
        "bugsnag.com",
        "sentry-cdn.com",
        "onesignal.com",
        "braze.com",
        "clevertap.com",
        "urbanairship.com",
        "optimizely.com",
        "vwo.com",
        "permutive.com",
        "lotame.com",
        "crwdcntrl.net",
        "liveramp.com",
        "uidapi.com",
        "id5-sync.com",
        "adsymptotic.com",
        "agkn.com",
        "everesttech.net",
        "imrworldwide.com",
        "moengage.com"
    )

    private val blockedPathKeywords = listOf(
        "/pagead/",
        "/adserver/",
        "/ads/js/",
        "/adservice/",
        "doubleclick",
        "googlesyndication",
        "/gtm.js",
        "/fbevents.js"
    )

    fun shouldBlock(requestUrl: String, pageHost: String): Boolean {
        val uri = runCatching { Uri.parse(requestUrl) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isEmpty()) return false

        if (pageHost.isNotEmpty() && (host == pageHost || host == "www.$pageHost")) {
            return false
        }

        if (isHostBlocked(host)) return true

        val lowerUrl = requestUrl.lowercase()
        return blockedPathKeywords.any { lowerUrl.contains(it) }
    }

    private fun isHostBlocked(host: String): Boolean {
        var current = host
        while (true) {
            if (blockedDomains.contains(current)) return true
            val dotIndex = current.indexOf('.')
            if (dotIndex == -1 || dotIndex == current.length - 1) break
            current = current.substring(dotIndex + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
}
