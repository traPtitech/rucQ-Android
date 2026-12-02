package jp.trap.rucq.api

import jp.trap.rucq.BuildConfig

object AppConfig {
    val baseURL: String get() = BuildConfig.BASE_URL.trimEnd('/')

    val traQChannelURL: String get() = "https://q.trap.jp/channels/${BuildConfig.TRAQ_CHANNEL_PATH}"

    val version: String get() = BuildConfig.VERSION_NAME
}
