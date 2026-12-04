package com.depromeet.checkout.infra.external.link

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** 링크 수집기를 띄운다. 필요한 키가 없어 프로필과 상관없이 같은 설정으로 뜬다. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LinkFetchProperties::class)
class LinkFetchConfiguration {
    @Bean
    fun httpLinkContentFetcher(properties: LinkFetchProperties): HttpLinkContentFetcher =
        HttpLinkContentFetcher(properties)
}
