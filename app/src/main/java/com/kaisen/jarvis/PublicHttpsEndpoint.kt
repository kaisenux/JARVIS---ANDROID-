package com.kaisen.jarvis

import java.net.Inet4Address
import java.net.InetAddress

/**
 * Reject DNS names that resolve to non-public destinations before outbound
 * requests. Call immediately before opening each connection.
 */
object PublicHttpsEndpoint {
    fun requirePublicHost(host: String) {
        val addresses = InetAddress.getAllByName(host)
        require(addresses.isNotEmpty() && addresses.all(::isPublicAddress)) {
            "Endpoint hostname must resolve only to public IP addresses."
        }
    }

    private fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress) return false

        val bytes = address.address
        if (address is Inet4Address) {
            val a = bytes[0].toInt() and 0xff
            val b = bytes[1].toInt() and 0xff
            val c = bytes[2].toInt() and 0xff
            return when {
                a == 0 || a == 10 || a == 127 || a >= 224 -> false
                a == 100 && b in 64..127 -> false
                a == 169 && b == 254 -> false
                a == 172 && b in 16..31 -> false
                a == 192 && (b == 0 || b == 168) -> false
                a == 192 && b == 88 && c == 99 -> false
                a == 198 && (b == 18 || b == 19 || (b == 51 && c == 100)) -> false
                a == 203 && b == 0 && c == 113 -> false
                else -> true
            }
        }

        // Permit globally routable IPv6 unicast only (2000::/3), excluding
        // the documentation prefix. Other special-use ranges are rejected.
        if (bytes.size == 16) {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            val inGlobalUnicast = first in 0x20..0x3f
            val documentation = first == 0x20 && second == 0x01 &&
                (bytes[2].toInt() and 0xff) == 0x0d &&
                (bytes[3].toInt() and 0xff) == 0xb8
            return inGlobalUnicast && !documentation
        }
        return false
    }
}
