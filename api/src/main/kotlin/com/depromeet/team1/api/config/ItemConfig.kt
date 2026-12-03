package com.depromeet.team1.api.config

import com.depromeet.team1.core.item.ItemLimitSettings
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/** 가져오기 하루 한도(item.limit.*)를 core 의 [ItemLimitSettings] 로 넘긴다. 값은 application.yml 에 있다. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ItemLimitProperties::class)
class ItemConfig {
    @Bean
    fun itemLimitSettings(properties: ItemLimitProperties): ItemLimitSettings = ItemLimitSettings(
        saveDaily = properties.saveDaily,
        retryDaily = properties.retryDaily,
        reclassifyDaily = properties.reclassifyDaily,
    )
}

@ConfigurationProperties("item.limit")
data class ItemLimitProperties(
    /** 하루(한국 시간 자정 기준)에 새로 저장할 수 있는 개수. 지운 저장물도 센다. */
    val saveDaily: Int,
    /** 하루에 다시 정리할 수 있는 횟수. */
    val retryDaily: Int,
    /** 하루에 재분류할 수 있는 횟수. */
    val reclassifyDaily: Int,
)
