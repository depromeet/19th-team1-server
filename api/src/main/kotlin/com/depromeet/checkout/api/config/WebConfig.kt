package com.depromeet.checkout.api.config

import com.depromeet.checkout.api.web.common.CurrentMemberIdArgumentResolver
import com.depromeet.checkout.core.member.MemberStatusService
import org.springframework.context.annotation.Configuration
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration(proxyBeanMethods = false)
class WebConfig(private val memberStatusService: MemberStatusService) : WebMvcConfigurer {
    override fun addArgumentResolvers(resolvers: MutableList<HandlerMethodArgumentResolver>) {
        resolvers.add(CurrentMemberIdArgumentResolver(memberStatusService))
    }
}
