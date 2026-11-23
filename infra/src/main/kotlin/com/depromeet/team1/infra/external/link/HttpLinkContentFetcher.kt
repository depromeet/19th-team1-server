package com.depromeet.team1.infra.external.link

import com.depromeet.team1.core.item.CollectLevel
import com.depromeet.team1.core.item.FetchMiss
import com.depromeet.team1.core.item.FetchedLink
import com.depromeet.team1.core.item.LinkContentFetcher
import com.depromeet.team1.core.item.Platform
import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import crawlercommons.robots.BaseRobotRules
import crawlercommons.robots.SimpleRobotRules
import crawlercommons.robots.SimpleRobotRulesParser
import org.apache.hc.client5.http.DnsResolver
import org.apache.hc.client5.http.SystemDefaultDnsResolver
import org.apache.hc.client5.http.config.ConnectionConfig
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.core5.util.Timeout
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.springframework.http.HttpHeaders
import org.springframework.http.InvalidMediaTypeException
import org.springframework.http.MediaType
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.ResourceAccessException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.util.UriComponents
import org.springframework.web.util.UriComponentsBuilder
import org.springframework.web.util.UriUtils
import tools.jackson.core.JacksonException
import tools.jackson.core.json.JsonReadFeature
import tools.jackson.databind.DeserializationFeature
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.io.ByteArrayInputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException
import java.net.http.HttpClient
import java.time.Clock
import java.time.Duration
import java.time.Instant

/**
 * 링크 수집기. 유튜브는 oEmbed(유튜브 공식 미리보기 API)로, 그 외는 웹 페이지 HTML 로 받는다. oEmbed 응답 DTO 는 이 파일 밖으로 내보내지 않는다.
 *
 * 웹 페이지는 [dnsResolver] 가 정한 IP 로 연결한다. 테스트는 모든 호스트를 가짜 서버로 보내는 해석기를 넣는다.
 * [allowLocalServer] 는 루프백의 가짜 서버로 보내는 테스트만 켠다. 켜면 루프백 IP 와 포트 검사만 풀린다(스킴·사용자 정보·다른 내부 IP 는 그대로).
 * 설정 파일로는 켤 수 없게 생성자 인자로만 둔다.
 */
class HttpLinkContentFetcher(
    private val properties: LinkFetchProperties,
    dnsResolver: DnsResolver = SystemDefaultDnsResolver.INSTANCE,
    private val allowLocalServer: Boolean = false,
    private val clock: Clock = Clock.systemUTC(),
) : LinkContentFetcher {
    private val oembedClient: RestClient = RestClient.builder()
        .requestFactory(
            JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(properties.connectTimeout).build(),
            ).apply { setReadTimeout(properties.readTimeout) },
        )
        .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent)
        .build()

    private val webClient: RestClient = RestClient.builder()
        .requestFactory(
            HttpComponentsClientHttpRequestFactory(
                HttpClients.custom()
                    .setConnectionManager(
                        PoolingHttpClientConnectionManagerBuilder.create()
                            .setDnsResolver(PublicAddressOnly(dnsResolver, allowLoopback = allowLocalServer))
                            .setDefaultConnectionConfig(
                                ConnectionConfig.custom()
                                    .setConnectTimeout(Timeout.of(properties.connectTimeout))
                                    .setSocketTimeout(Timeout.of(properties.readTimeout))
                                    .build(),
                            )
                            .build(),
                    )
                    .disableRedirectHandling()
                    // 기본 재시도는 Retry-After 만큼 상한 없이 기다린다. 다시 할지는 작업 재시도가 정한다.
                    .disableAutomaticRetries()
                    // 링크마다 따로 받는 요청이라 쿠키를 남기지 않는다. 남기면 다른 회원의 요청에 실린다.
                    .disableCookieManagement()
                    .build(),
            ),
        )
        // 브라우저나 다른 봇인 척하지 않고 우리 봇 이름을 밝힌다(oEmbed 도 같다). 사이트는 이 이름으로 robots.txt 규칙을 정한다.
        .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent)
        .build()

    override fun fetch(url: String): FetchedLink {
        val uri = UriComponentsBuilder.fromUriString(url).build()
        // 호스트는 대소문자를 가리지 않고, 끝의 점(`musinsa.com.`)은 같은 호스트다.
        val host = uri.host?.lowercase()?.removeSuffix(".").orEmpty()
        if (host.isUnder(NOT_REQUESTED_DOMAINS)) return notRequested(url, Platform.OTHER)
        if (host == YOUTUBE_SHORT_HOST || host.isUnder(YOUTUBE_DOMAINS)) {
            // 유튜브는 oEmbed 만 쓴다. 영상이 아닌 주소(채널, 재생목록 등)는 페이지를 요청하지 않는다.
            val videoId = youtubeVideoId(uri, host) ?: return notRequested(url, Platform.YOUTUBE)
            return fetchYouTubeVideo(url, videoId)
        }
        val platform = when {
            host.isUnder(BLOG_DOMAINS) -> Platform.BLOG
            host.isUnder(NOTION_DOMAINS) -> Platform.NOTION
            else -> Platform.OTHER
        }
        return fetchWebPage(naverBlogMobileUrl(uri, host) ?: url, platform)
    }

    private fun fetchYouTubeVideo(url: String, videoId: String): FetchedLink {
        val oembed = oembedClient.get()
            .uri("${properties.youtubeOembedUrl}?url={url}&format=json", "https://www.youtube.com/watch?v=$videoId")
            .retrieve()
            .body(YouTubeOembed::class.java)
        return FetchedLink(
            finalUrl = url,
            platform = Platform.YOUTUBE,
            collectLevel = CollectLevel.AUTO,
            title = oembed?.title,
            author = oembed?.authorName,
            description = null,
            body = null,
            ogImageUrl = oembed?.thumbnailUrl,
            miss = null,
        )
    }

    private fun fetchWebPage(url: String, platform: Platform): FetchedLink {
        // 검사한 주소 객체를 그대로 요청에 쓴다. 다시 해석하면 검사한 것과 다른 주소가 될 수 있다.
        val uri = URI.create(url)
        if (!uri.isAllowedForm()) return unsafeAddress(url, platform)
        return try {
            if (!robotsRules(uri).isAllowed(url)) return robotsDisallowed(url, platform)
            fetchHtml(uri, platform)
        } catch (e: ResourceAccessException) {
            if (e.cause !is UnsafeAddressException) throw e
            unsafeAddress(url, platform)
        }
    }

    /**
     * http·https 이고 포트가 80·443(생략 포함)이며 사용자 정보(`user:pw@`)가 없는 주소만 받는다. 가짜 서버 테스트는 포트를 묻지 않는다.
     * 호스트를 읽지 못한 주소(`a_b.example:8080` 처럼 `_` 가 든 호스트)는 JDK 가 포트·사용자 정보를 비워 두지만 Apache 는 그대로 연결하므로 받지 않는다.
     */
    private fun URI.isAllowedForm(): Boolean = host != null &&
        scheme?.lowercase() in WEB_SCHEMES &&
        rawUserInfo == null &&
        (allowLocalServer || port in WEB_PORTS)

    /** 호스트(스킴·호스트·포트)마다 받은 robots.txt 규칙과 받은 시각. 오래 안 쓴 것부터 [ROBOTS_CACHE_SIZE] 개를 넘으면 버린다. */
    private val robotsCache = object : LinkedHashMap<String, CachedRobots>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedRobots>) = size > ROBOTS_CACHE_SIZE
    }

    /** 그 호스트의 robots.txt 규칙. [ROBOTS_TTL] 동안 다시 받지 않는다. */
    private fun robotsRules(uri: URI): BaseRobotRules {
        // 기억해 두는 키와 요청하는 주소를 같은 값으로 쓴다. 다르면 다른 주소에서 받은 규칙이 이 호스트의 규칙으로 기억된다.
        val robotsUrl = robotsUrlOf(uri)
        val key = robotsUrl.toString()
        val now = clock.instant()
        synchronized(robotsCache) { robotsCache[key] }
            ?.takeIf { it.fetchedAt.plus(ROBOTS_TTL).isAfter(now) }
            ?.let { return it.rules }
        val rules = fetchRobotsRules(robotsUrl)
        // 일시 실패(모두 금지로 미뤄 둔 결과)는 기억하지 않는다. 기억하면 서버가 잠깐 오류를 낸 호스트를 24시간 막는다.
        if (!rules.isDeferVisits) synchronized(robotsCache) { robotsCache[key] = CachedRobots(rules, now) }
        return rules
    }

    /**
     * robots.txt 를 받아 해석한다. 2xx 가 아니면 상태 코드로 정한다(RFC 9309).
     * 4xx 는 모두 허용, 429·5xx 는 일시 실패로 모두 금지다. 3xx 도 지금은 리다이렉트를 따라가지 않아 일시 실패로 본다.
     */
    private fun fetchRobotsRules(robotsUrl: URI): BaseRobotRules =
        webClient.get().uri(robotsUrl).exchange { _, response ->
            if (response.statusCode.is2xxSuccessful) {
                ROBOTS_PARSER.parseContent(
                    robotsUrl.toString(),
                    response.body.readAllBytes(),
                    response.headers.getFirst(HttpHeaders.CONTENT_TYPE),
                    listOf(properties.robotName),
                )
            } else if (response.statusCode.value() == 429) {
                // 호출 한도 초과는 4xx 지만 일시 실패다. 모두 허용으로 두면 막힌 주소도 받게 되므로 5xx 처럼 미룬다.
                SimpleRobotRules(SimpleRobotRules.RobotRulesMode.ALLOW_NONE).apply { isDeferVisits = true }
            } else {
                ROBOTS_PARSER.failedFetch(response.statusCode.value())
            }
        }!!

    private fun fetchHtml(uri: URI, platform: Platform): FetchedLink {
        val url = uri.toString()
        // 응답 변환기를 거치지 않고 바이트로 받는다. 변환기는 Content-Type 의 모르는 charset 에서 예외를 던진다.
        val page = webClient.get().uri(uri).exchange { _, response ->
            when {
                // 노션은 봇 UA 로 요청한 비공개 페이지에 404 를 준다. 없는 페이지와 구분되지 않아 둘 다 비공개로 본다.
                platform == Platform.NOTION && response.statusCode.value() == 404 -> null
                response.statusCode.isError -> throw RestClientResponseException(
                    "링크 응답 오류",
                    response.statusCode,
                    response.statusText,
                    null,
                    null,
                    null,
                )
                else -> RawPage(response.headers.getFirst(HttpHeaders.CONTENT_TYPE), response.body.readAllBytes())
            }
        } ?: return privateNotion(url)
        val document = Jsoup.parse(ByteArrayInputStream(page.body), page.charset(), url)
        return FetchedLink(
            finalUrl = url,
            // 목록에 없는 블로그도 페이지가 블로그 글이라고 밝히면 BLOG 다.
            platform = if (platform == Platform.OTHER && document.declaresBlog()) Platform.BLOG else platform,
            collectLevel = CollectLevel.AUTO,
            title = document.meta("property", "og:title") ?: document.title().ifBlank { null },
            author = document.meta("name", "author"),
            description = document.meta("property", "og:description") ?: document.meta("name", "description"),
            body = document.bodyText(),
            ogImageUrl = document.selectFirst("meta[property=og:image]")?.absUrl("content")?.ifBlank { null },
            miss = null,
        )
    }

    private companion object {
        /** 요청하지 않는 곳. 약관이나 봇 차단 때문에 요청하지 않는다. 도메인과 그 하위 도메인을 모두 막는다. */
        val NOT_REQUESTED_DOMAINS = setOf(
            // SNS
            "instagram.com",
            "x.com",
            "twitter.com",
            "pinterest.com",
            "pinterest.co.kr",
            // 지도
            "map.kakao.com",
            "map.naver.com",
            // 쇼핑·선물
            "gift.kakao.com",
            "coupang.com",
            "smartstore.naver.com",
            "musinsa.com",
            "29cm.co.kr",
            "ohou.se",
            // 뉴스
            "news.naver.com",
        )

        /** 블로그. 도메인과 그 하위 도메인이 BLOG 다. 목록에 없어도 페이지가 JSON-LD 로 블로그라고 밝히면 BLOG 다. */
        val BLOG_DOMAINS = setOf(NAVER_BLOG_HOST, "tistory.com", "velog.io", "brunch.co.kr", "medium.com")

        /** 노션. 공개 페이지(`*.notion.site`)와 노션 앱 주소다. */
        val NOTION_DOMAINS = setOf("notion.site", "notion.so", "app.notion.com")

        /** 유튜브. 도메인과 그 하위 도메인, 그리고 단축 주소 호스트(`youtu.be`)가 YOUTUBE 다. */
        val YOUTUBE_DOMAINS = setOf("youtube.com", "youtube-nocookie.com")
    }
}

/** 호스트가 [domains] 의 도메인이거나 그 하위 도메인인지. */
private fun String.isUnder(domains: Set<String>): Boolean = domains.any { this == it || endsWith(".$it") }

/** 비공개 노션 페이지의 결과. 주소의 제목 조각만 제목으로 쓴다. */
private fun privateNotion(url: String) = FetchedLink(
    finalUrl = url,
    platform = Platform.NOTION,
    collectLevel = CollectLevel.AUTO,
    title = notionTitleFragment(url),
    author = null,
    description = null,
    body = null,
    ogImageUrl = null,
    miss = FetchMiss.BLOCKED,
)

/** 노션 주소 끝의 `{제목}-{페이지 ID 32자}` 에서 제목 조각. 하이픈은 띄어쓰기로 바꾼다. 조각이 없으면 null 이다. */
private fun notionTitleFragment(url: String): String? {
    val lastSegment = UriComponentsBuilder.fromUriString(url).build().pathSegments.lastOrNull() ?: return null
    return UriUtils.decode(lastSegment, Charsets.UTF_8)
        .replace(NOTION_PAGE_ID_SUFFIX, "")
        .replace('-', ' ')
        .trim()
        .ifBlank { null }
}

private val NOTION_PAGE_ID_SUFFIX = Regex("-?[0-9a-f]{32}$")

/** 서버 안쪽을 가리키거나 허용하지 않는 형태의 주소라 요청하지 않았다. 수집 수준은 경로로 정한 그대로다. */
private fun unsafeAddress(url: String, platform: Platform) = FetchedLink(
    finalUrl = url,
    platform = platform,
    collectLevel = CollectLevel.AUTO,
    title = null,
    author = null,
    description = null,
    body = null,
    ogImageUrl = null,
    miss = FetchMiss.UNSAFE_ADDRESS,
)

/** 그 호스트의 robots.txt 주소. 같은 호스트를 대소문자·끝의 점·기본 포트 생략으로 다르게 적어도 같은 주소가 된다. */
private fun robotsUrlOf(uri: URI): URI {
    val scheme = uri.scheme.lowercase()
    val defaultPort = if (scheme == "https") 443 else 80
    val port = if (uri.port == defaultPort) -1 else uri.port
    return URI(scheme, null, uri.host.lowercase().removeSuffix("."), port, "/robots.txt", null, null)
}

/** 사이트의 robots.txt 가 막아 요청하지 않았다. 수집 수준은 경로로 정한 그대로다. */
private fun robotsDisallowed(url: String, platform: Platform) = FetchedLink(
    finalUrl = url,
    platform = platform,
    collectLevel = CollectLevel.AUTO,
    title = null,
    author = null,
    description = null,
    body = null,
    ogImageUrl = null,
    miss = FetchMiss.ROBOTS_DISALLOWED,
)

private class CachedRobots(val rules: BaseRobotRules, val fetchedAt: Instant)

/** robots.txt 를 다시 받는 간격. RFC 9309 는 24시간보다 오래 두지 말라고 한다. */
private val ROBOTS_TTL: Duration = Duration.ofHours(24)

/** 기억하는 호스트 수의 상한. 회원이 저장하는 호스트가 끝없이 늘어도 메모리를 다 쓰지 않게 한다. */
private const val ROBOTS_CACHE_SIZE = 1_000

/** Crawl-delay 상한을 두지 않는다. 링크 하나에 페이지를 한 번만 받으므로, 상한을 넘은 사이트를 모두 금지로 볼 이유가 없다. */
private val ROBOTS_PARSER = SimpleRobotRulesParser().apply { setMaxCrawlDelay(Long.MAX_VALUE) }

/** 연결 직전에 해석한 IP 가 서버 안쪽을 가리키면 연결하지 않는다. 리다이렉트된 주소와 다시 해석한 DNS 도 여기를 지난다. */
private class PublicAddressOnly(private val delegate: DnsResolver, private val allowLoopback: Boolean) : DnsResolver {
    override fun resolve(host: String): Array<InetAddress> {
        val addresses = delegate.resolve(host)
        val blocked = addresses.filter { it.isInternal() && !(allowLoopback && it.isLoopbackAddress) }
        if (blocked.isNotEmpty()) throw UnsafeAddressException(host)
        return addresses
    }

    override fun resolveCanonicalHostname(host: String): String = delegate.resolveCanonicalHostname(host)
}

/**
 * 서버 안쪽을 가리키는 IP 인지. 루프백, 사설망, 링크로컬(클라우드 메타데이터 169.254.169.254 포함), 0.0.0.0/8, 멀티캐스트,
 * CGNAT(100.64.0.0/10), 특수 용도 IPv4(192.0.0.0/24, 198.18.0.0/15, 240.0.0.0/4 와 브로드캐스트), IPv6 ULA(fc00::/7)다.
 * IPv4 를 그대로 품는 IPv6(IPv4-mapped, IPv4-translated, NAT64 `64:ff9b::/96`)는 안의 IPv4 로 검사한다.
 * NAT64 는 IPv6 전용 망의 DNS64 가 IPv4 전용 사이트에 주는 주소라 공인 IPv4 면 받는다.
 * 그 밖에 IPv4 를 품는 IPv6(NAT64 지역용, 6to4, Teredo, IPv4-compatible)는 통째로 막는다.
 */
private fun InetAddress.isInternal(): Boolean {
    if (isAnyLocalAddress ||
        isLoopbackAddress ||
        isLinkLocalAddress ||
        isSiteLocalAddress ||
        isMulticastAddress
    ) {
        return true
    }
    val bytes = address.map { it.toInt() and 0xFF }
    return when {
        this is Inet4Address -> bytes[0] == 0 ||
            bytes[0] >= 240 ||
            (bytes[0] == 100 && bytes[1] in 64..127) ||
            (bytes[0] == 198 && bytes[1] in 18..19) ||
            (bytes[0] == 192 && bytes[1] == 0 && bytes[2] == 0)
        // JDK 는 mapped 를 문자열에서 만들 때만 IPv4 로 바꾼다. 바이트나 다른 해석기에서 온 주소는 IPv6 객체 그대로다.
        IPV6_WRAPPING_IPV4.any { prefix -> bytes.startsWith(prefix) } ->
            InetAddress.getByAddress(address.copyOfRange(12, 16)).isInternal()
        bytes[0] and 0xFE == 0xFC -> true
        else -> IPV6_EMBEDDING_IPV4.any { prefix -> bytes.startsWith(prefix) }
    }
}

private fun List<Int>.startsWith(prefix: List<Int>): Boolean = prefix.indices.all { this[it] == prefix[it] }

/** 뒤 4바이트에 IPv4 를 그대로 품는 IPv6 대역의 앞 12바이트. IPv4-mapped(::ffff:0:0/96), IPv4-translated(::ffff:0:0:0/96), NAT64(64:ff9b::/96). */
private val IPV6_WRAPPING_IPV4 = listOf(
    List(10) { 0 } + listOf(0xFF, 0xFF),
    List(8) { 0 } + listOf(0xFF, 0xFF, 0, 0),
    listOf(0x00, 0x64, 0xFF, 0x9B) + List(8) { 0 },
)

/**
 * 통째로 막는, IPv4 를 품는 IPv6 대역의 앞 바이트. NAT64 의 나머지(64:ff9b::/32, 지역용 `64:ff9b:1::/48` 포함. `/96` 은 위에서 안의 IPv4 로 본다),
 * 6to4(2002::/16), Teredo(2001::/32), IPv4-compatible(::/96, `::` 와 `::1` 은 위에서 걸린다).
 */
private val IPV6_EMBEDDING_IPV4 = listOf(
    listOf(0x00, 0x64, 0xFF, 0x9B),
    listOf(0x20, 0x02),
    listOf(0x20, 0x01, 0x00, 0x00),
    List(12) { 0 },
)

/** 요청하면 안 되는 주소. 해석기가 던질 수 있는 [UnknownHostException] 으로 둔다. */
private class UnsafeAddressException(host: String) : UnknownHostException("요청하지 않는 주소: $host")

/** 요청하지 않은 링크의 결과. 수집 수준은 경로로 정하므로 LINK_MEMO 다. */
private fun notRequested(url: String, platform: Platform) = FetchedLink(
    finalUrl = url,
    platform = platform,
    collectLevel = CollectLevel.LINK_MEMO,
    title = null,
    author = null,
    description = null,
    body = null,
    ogImageUrl = null,
    miss = FetchMiss.NOT_REQUESTED,
)

/** 변환하지 않은 웹 페이지 응답. */
private class RawPage(private val contentType: String?, val body: ByteArray) {
    /** 헤더의 문자 인코딩. 없거나 모르는 값이면 null 로 두어 jsoup 이 페이지의 meta charset 으로 정하게 한다. */
    fun charset(): String? = try {
        contentType?.let { MediaType.parseMediaType(it).charset?.name() }
    } catch (_: InvalidMediaTypeException) {
        null
    }
}

/** 본문 글자. 본문이 아닌 영역(#47 방식)을 빼고 남은 글자를 공백 하나로 이어 붙인다. */
private fun Document.bodyText(): String? {
    val body = body().clone()
    body.select(NON_CONTENT_TAGS).remove()
    return body.text().ifBlank { null }
}

private const val NON_CONTENT_TAGS = "script, style, noscript, svg, nav, footer, header, form"

/**
 * 페이지가 JSON-LD 최상위 타입(`@graph` 항목 포함)으로 블로그 글이나 블로그(`BlogPosting`, `Blog`)라고 밝혔는지.
 * 안쪽 객체(작성자 등)의 타입은 보지 않는다. RSS·generator·og:type 은 뉴스에도 있어 쓰지 않는다.
 */
private fun Document.declaresBlog(): Boolean = select("script[type=application/ld+json]").any { script ->
    jsonLdTopLevelTypes(script.data()).any { it in BLOG_JSON_LD_TYPES }
}

/** JSON-LD 최상위 항목들의 `@type` 이름. `http://schema.org/BlogPosting` 같은 전체 주소는 끝의 이름만 쓴다. 읽지 못하면 비어 있다. */
private fun jsonLdTopLevelTypes(json: String): List<String> {
    val root = try {
        LENIENT_JSON.readTree(json.withoutHtmlWrapper())
    } catch (_: JacksonException) {
        return emptyList()
    }
    val items = root.asNodes()
    return (items + items.flatMap { it.path("@graph").asNodes() })
        .flatMap { it.path("@type").asNodes() }
        .filter { it.isString }
        .map { it.stringValue().substringAfterLast('/').substringAfterLast(':') }
}

/** 배열이면 그 항목들, 값이 없으면 빈 목록, 그 밖에는 자기 하나다. JSON-LD 는 항목이 하나면 배열 없이 쓸 수 있다. */
private fun JsonNode.asNodes(): List<JsonNode> = when {
    isArray -> toList()
    isMissingNode || isNull -> emptyList()
    else -> listOf(this)
}

/** 앞뒤의 HTML 주석 표시(`<!--`, `-->`)를 떼고, CDATA 표시(`<![CDATA[`, `]]>`)는 어디에 있든 지운다. 그 표시를 감싼 `/* */` 는 주석 허용으로 읽는다. */
private fun String.withoutHtmlWrapper(): String =
    trim().removePrefix("<!--").removeSuffix("-->").replace("<![CDATA[", "").replace("]]>", "")

/** 실제 페이지의 JSON-LD 는 엄격한 JSON 이 아닐 때가 많다. 문자열 안 줄바꿈, 끝의 쉼표, 주석을 받아 주고, 첫 값 뒤에 남은 글자(`;` 등)는 읽지 않는다. */
private val LENIENT_JSON: JsonMapper = JsonMapper.builder()
    .enable(
        JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS,
        JsonReadFeature.ALLOW_TRAILING_COMMA,
        JsonReadFeature.ALLOW_JAVA_COMMENTS,
    )
    .disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    .build()

private val BLOG_JSON_LD_TYPES = setOf("BlogPosting", "Blog")

/** `<meta {attribute}="{value}" content="…">` 의 content. 없거나 비어 있으면 null 이다. */
private fun Document.meta(attribute: String, value: String): String? =
    selectFirst("meta[$attribute=$value]")?.attr("content")?.ifBlank { null }

/**
 * 네이버 블로그 글 주소를 모바일 주소(`m.blog.naver.com/{blogId}/{logNo}`)로 바꾼다.
 * PC 주소의 HTML 은 본문을 iframe 안에 둬서 모바일 주소로 받는다. 글 주소가 아니면 null 이다.
 */
private fun naverBlogMobileUrl(uri: UriComponents, host: String): String? {
    if (host != NAVER_BLOG_HOST && host != NAVER_BLOG_MOBILE_HOST) return null
    val segments = uri.pathSegments
    val query = uri.queryParams
    val first = segments.firstOrNull()
    val (blogId, logNo) = when {
        // 글 보기·글 목록 화면(`PostView.naver?blogId=&logNo=`). 다른 `.naver`·`.nhn` 화면은 글 주소가 아니다.
        first != null && first.isNaverPage() ->
            if (first.substringBeforeLast('.') in
                NAVER_BLOG_POST_PAGES
            ) {
                query.getFirst("blogId") to query.getFirst("logNo")
            } else {
                return null
            }
        // 옛 공유 주소 `/{blogId}?Redirect=Log&logNo={logNo}`
        segments.size == 1 && query.getFirst("Redirect") == "Log" -> segments[0] to query.getFirst("logNo")
        segments.size == 2 -> segments[0] to segments[1]
        else -> return null
    }
    if (blogId == null ||
        !NAVER_BLOG_ID.matches(blogId) ||
        logNo.isNullOrEmpty() ||
        !logNo.all { it in '0'..'9' }
    ) {
        return null
    }
    return UriComponentsBuilder.newInstance()
        .scheme(uri.scheme)
        .host(NAVER_BLOG_MOBILE_HOST)
        .port(uri.port)
        .pathSegment(blogId, logNo)
        .build()
        .toUriString()
}

/** 유튜브 주소에서 영상 ID 를 뽑는다. watch·youtu.be·shorts·live·embed·v 형태를 받고, 영상이 아니면 null 이다. */
private fun youtubeVideoId(uri: UriComponents, host: String): String? {
    val segments = uri.pathSegments
    val candidate = if (host == YOUTUBE_SHORT_HOST) {
        segments.firstOrNull()
    } else {
        when (segments.firstOrNull()) {
            "watch" -> uri.queryParams.getFirst("v")
            // 옛 임베드 주소는 `?` 없이 `/v/{id}&hl=en` 처럼 경로 뒤에 `&` 로 값을 붙인다. youtu.be 는 이 형태가 없어 자르지 않는다.
            "shorts", "live", "embed", "v" -> segments.getOrNull(1)?.substringBefore('&')
            else -> null
        }
    }
    return candidate?.takeIf { YOUTUBE_VIDEO_ID.matches(it) && it !in YOUTUBE_NON_VIDEO_EMBEDS }
}

/** 영상 ID 자리에 오지만 영상이 아닌 임베드 경로. 재생목록(`videoseries`)과 채널 라이브(`live_stream`)다. 둘 다 11자다. */
private val YOUTUBE_NON_VIDEO_EMBEDS = setOf("videoseries", "live_stream")

/** 유튜브 영상 ID 는 영문·숫자·`_`·`-` 11자다. */
private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

private const val YOUTUBE_SHORT_HOST = "youtu.be"

private const val NAVER_BLOG_HOST = "blog.naver.com"

private const val NAVER_BLOG_MOBILE_HOST = "m.blog.naver.com"

/** 쿼리의 `logNo` 로 글 하나를 가리키는 네이버 블로그 화면. 확장자(`.naver`, 옛 공유 링크의 `.nhn`)는 뗀 이름이다. */
private val NAVER_BLOG_POST_PAGES = setOf("PostView", "PostList")

private val WEB_SCHEMES = setOf("http", "https")

/** 생략한 포트(-1)는 스킴의 기본 포트다. */
private val WEB_PORTS = setOf(-1, 80, 443)

/** 네이버 블로그 아이디. 쿼리에서 온 값은 `/`·`?` 가 섞일 수 있어 이 형태일 때만 주소에 넣는다. */
private val NAVER_BLOG_ID = Regex("[A-Za-z0-9_-]+")

/** 네이버 화면 경로(`PostView.naver`, `PostList.nhn` 등)인지. */
private fun String.isNaverPage(): Boolean = endsWith(".naver") || endsWith(".nhn")

@JsonIgnoreProperties(ignoreUnknown = true)
private data class YouTubeOembed(
    val title: String?,
    @JsonProperty("author_name") val authorName: String?,
    @JsonProperty("thumbnail_url") val thumbnailUrl: String?,
)
