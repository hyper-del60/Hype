package com.mist.launcher

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Offline unlock-code ka hisaab (Android se koi lena-dena nahi, isliye alag se test ho sakta hai).
 *
 * Request code  = is phone ki ID ka chhota hash (8 akshar).
 * Unlock code   = request code par SECRET se bana HMAC (10 akshar). Wahi code sirf usi phone par chalta hai.
 *
 * SECRET sirf aapke paas rehna chahiye. Wahi SECRET unlock-generator.html mein bhi hai.
 * Dhyan: APK ke andar rakha koi bhi secret jaankar log decompile karke nikaal sakte hain.
 */
object LicenseCore {
    private const val SECRET = "30492e030357a91938a086b77a93cbc8e53a365d41f45c46712e5596f8f3dec5"

    // 32 akshar: I, O, 0, 1 nahi hain (confuse hote hain).
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** bytes ke pehle `chars * 5` bit ko 5-5 bit ke akshar mein badalta hai. */
    private fun base32(bytes: ByteArray, chars: Int): String {
        val sb = StringBuilder()
        for (i in 0 until chars) {
            val bitPos = i * 5
            val byteIdx = bitPos / 8
            val shift = bitPos % 8
            var v = (bytes[byteIdx].toInt() and 0xFF) shl 8
            if (byteIdx + 1 < bytes.size) v = v or (bytes[byteIdx + 1].toInt() and 0xFF)
            sb.append(ALPHABET[(v shr (11 - shift)) and 0x1F])
        }
        return sb.toString()
    }

    /** Phone ki ID se 8 akshar ka request code. */
    fun requestCodeFor(deviceId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(("mist-req:" + deviceId).toByteArray(Charsets.UTF_8))
        return base32(digest, 8)
    }

    /** Request code se 10 akshar ka unlock code (generator isi ko banata hai). */
    fun unlockCodeFor(request: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(("mist-unlock:" + normalize(request)).toByteArray(Charsets.UTF_8))
        return base32(digest, 10)
    }

    /** Capital, aur sirf valid akshar rakhta hai (space aur - hat jaate hain). */
    fun normalize(input: String): String = input.uppercase().filter { it in ALPHABET }

    fun isValid(request: String, input: String): Boolean {
        val typed = normalize(input)
        return typed.length == 10 && typed == unlockCodeFor(request)
    }

    /** "ABCDEFGH" -> "ABCD-EFGH". */
    fun pretty(code: String, group: Int): String = code.chunked(group).joinToString("-")
}
