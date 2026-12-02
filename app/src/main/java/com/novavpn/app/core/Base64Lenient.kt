package com.novavpn.app.core

import android.util.Base64

/**
 * Decodes base64 text as UTF-8, tolerating the URL-safe alphabet, missing padding and stray whitespace
 * (share links and subscription bodies come in all of these). Throws on text that is not base64.
 */
internal fun decodeBase64Lenient(text: String): String {
    var t = text.filter { !it.isWhitespace() }.replace('-', '+').replace('_', '/')
    while (t.length % 4 != 0) t += "="
    return String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8)
}
