package com.vlakor.music.data.network

import java.net.URI

object ServerUrl {
    fun normalize(input: String): String {
        val value = input.trim()
        require(value.isNotEmpty()) { "Введите HTTPS-адрес сервера." }

        val uri = try {
            URI(value)
        } catch (_: Exception) {
            throw IllegalArgumentException("Адрес сервера имеет неверный формат.")
        }

        require(uri.scheme?.equals("https", ignoreCase = true) == true &&
            !uri.host.isNullOrBlank()) {
            "Для подключения укажите полный HTTPS-адрес, например https://music.example.com."
        }
        require(uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null) {
            "В адресе сервера не должно быть логина, пароля, параметров или якоря."
        }

        return value.trimEnd('/') + "/"
    }
}
