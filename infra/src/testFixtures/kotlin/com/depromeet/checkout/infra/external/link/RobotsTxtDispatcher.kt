package com.depromeet.checkout.infra.external.link

import mockwebserver3.MockResponse
import mockwebserver3.QueueDispatcher
import mockwebserver3.RecordedRequest
import java.util.concurrent.ConcurrentHashMap

/**
 * robots.txt 요청을 페이지 요청과 나눠 답하는 가짜 HTTP 서버 Dispatcher.
 * 링크 수집기는 페이지마다 그 호스트의 robots.txt 를 먼저 요청한다. 테스트가 페이지 응답만 넣으면 되도록
 * `/robots.txt` 에는 [robotsByHost] 에 그 호스트의 응답이 있으면 그것으로, 없으면 [robots] 로 답한다(기본 404, 모두 허용).
 * 나머지 요청에는 넣어 둔 응답을 차례로 준다.
 */
class RobotsTxtDispatcher : QueueDispatcher() {
    @Volatile
    var robots: MockResponse = MockResponse.Builder().code(404).build()

    val robotsByHost = ConcurrentHashMap<String, MockResponse>()

    @Volatile
    var pageRequests = 0
        private set

    @Volatile
    var robotsRequests = 0
        private set

    override fun dispatch(request: RecordedRequest): MockResponse {
        if (request.url.encodedPath == "/robots.txt") {
            robotsRequests++
            return robotsByHost[request.url.host] ?: robots
        }
        pageRequests++
        return super.dispatch(request)
    }
}
