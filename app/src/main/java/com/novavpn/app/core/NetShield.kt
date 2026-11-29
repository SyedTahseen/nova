package com.novavpn.app.core

/**
 * NetShield: connections to well-known ad, tracker and analytics domains are sent to Xray's "block" outbound.
 * Xray sniffs the domain from TLS / HTTP / QUIC traffic on the tunnel, so this works for HTTPS too.
 * `domain:` entries also match every subdomain.
 */
object NetShield {
    val blockedDomains: List<String> = listOf(
        // Google ads / analytics
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
        "admob.com", "app-measurement.com", "analytics.google.com",
        // Meta / social trackers
        "an.facebook.com", "pixel.facebook.com", "graph.facebook.com.edgekey.net", "ads.twitter.com",
        "analytics.twitter.com", "static.ads-twitter.com", "ads.linkedin.com", "analytics.tiktok.com",
        "ads.tiktok.com", "business-api.tiktok.com", "ads.pinterest.com", "log.pinterest.com",
        "ads.reddit.com", "events.redditmedia.com", "ads.snapchat.com", "sc-analytics.appspot.com",
        "ads.youtube.com", "ads.yahoo.com", "analytics.yahoo.com", "adserver.yahoo.com",
        // Ad networks / exchanges
        "adnxs.com", "adsrvr.org", "adform.net", "advertising.com", "criteo.com", "criteo.net",
        "taboola.com", "outbrain.com", "revcontent.com", "mgid.com", "pubmatic.com", "rubiconproject.com",
        "openx.net", "casalemedia.com", "indexww.com", "smartadserver.com", "lijit.com", "sharethrough.com",
        "33across.com", "media.net", "bidswitch.net", "contextweb.com", "yieldmo.com", "moatads.com",
        "amazon-adsystem.com", "adcolony.com", "applovin.com", "unityads.unity3d.com", "ads.unity3d.com",
        "vungle.com", "chartboost.com", "inmobi.com", "mopub.com", "tapjoy.com", "ironsrc.com", "supersonicads.com",
        "startappservice.com", "fyber.com", "smaato.net", "adjust.com", "adjust.io", "appsflyer.com",
        "branch.io", "kochava.com", "singular.net", "airship.com",
        // Analytics / tracking
        "scorecardresearch.com", "quantserve.com", "quantcount.com", "chartbeat.com", "chartbeat.net",
        "hotjar.com", "hotjar.io", "mouseflow.com", "fullstory.com", "crazyegg.com", "segment.io", "segment.com",
        "mixpanel.com", "amplitude.com", "heap.io", "heapanalytics.com", "newrelic.com", "nr-data.net",
        "bugsnag.com", "sentry.io", "crashlytics.com", "flurry.com", "optimizely.com", "demdex.net",
        "omtrdc.net", "2o7.net", "everesttech.net", "krxd.net", "bluekai.com", "exelator.com", "eyeota.net",
        "rlcdn.com", "adsymptotic.com", "agkn.com", "tapad.com", "turn.com", "mathtag.com", "serving-sys.com",
        "bat.bing.com", "clarity.ms", "yandex.ru.metrica", "mc.yandex.ru", "metrika.yandex.ru",
        // Vendor telemetry
        "metrics.icloud.com", "iadsdk.apple.com", "advertising.apple.com", "ads.samsung.com",
        "samsungads.com", "smetrics.samsung.com", "analytics.samsungknox.com", "data.mistat.xiaomi.com",
        "tracking.miui.com", "ad.xiaomi.com", "api.ad.xiaomi.com", "ads.huawei.com", "metrics.data.hicloud.com",
        "logservice.hicloud.com", "ads.oppomobile.com", "adx.ads.oppomobile.com", "ck.ads.heytapmobi.com",
    ).distinct()
}
