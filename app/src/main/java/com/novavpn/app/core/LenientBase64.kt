package com.novavpn.app.core

import android.util.Base64

/**
 * Base64 as it appears in share links and subscriptions: either alphabet (standard or URL-safe),
 * padding optional, whitespace and line breaks ignored.
 */
internal object LenientBase64 {

    /** Decodes [text] to a UTF-8 string. Throws [IllegalArgumentException] when it isn't base64. */
    fun decode(text: String): String {
        var t = text.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
        while (t.length % 4 != 0) t += "="
        return String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8)
    }

    fun decodeOrNull(text: String): String? = runCatching { decode(text) }.getOrNull()
}
