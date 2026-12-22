package com.example

import com.example.navigation.NavUriCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavUriCodecTest {

    @Test
    fun `encode and decode round trips content URIs with special characters`() {
        val original = "content://com.android.providers.media.documents/document/video%3A12345?foo=bar&baz=1"
        val encoded = NavUriCodec.encode(original)
        assertEquals(original, NavUriCodec.decode(encoded))
    }

    @Test
    fun `decode returns null for blank or invalid Base64`() {
        assertNull(NavUriCodec.decode(""))
        assertNull(NavUriCodec.decode("!!!not-base64!!!"))
    }
}
