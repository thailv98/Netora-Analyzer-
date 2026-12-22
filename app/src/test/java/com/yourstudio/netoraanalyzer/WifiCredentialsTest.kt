package com.yourstudio.netoraanalyzer

import com.yourstudio.netoraanalyzer.model.WifiCredentials
import com.yourstudio.netoraanalyzer.model.WifiCredentials.Problem
import com.yourstudio.netoraanalyzer.model.WifiCredentials.Security
import com.yourstudio.netoraanalyzer.ui.common.Csv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WifiCredentialsTest {

    @Test
    fun writesTheStandardFormat() {
        assertEquals("WIFI:T:WPA;S:Home;P:secret123;;", WifiCredentials("Home", "secret123", Security.WPA).encode())
        assertEquals("WIFI:T:nopass;S:Cafe;H:true;;", WifiCredentials("Cafe", "ignored", Security.NONE, true).encode())
        assertEquals(
            """WIFI:T:WPA;S:a\;b\,c;P:p\:w\\d\"8;;""",
            WifiCredentials("a;b,c", "p:w\\d\"8", Security.WPA).encode()
        )
    }

    @Test
    fun readsBackWhatItWrites() {
        listOf(
            WifiCredentials("""we;ird\,:"net""", """p;a\s:s"w,ord;;""", Security.WPA, true),
            WifiCredentials("Café ☕", "password", Security.WPA3),
            WifiCredentials("x", "", Security.NONE)
        ).forEach { assertEquals(it, WifiCredentials.parse(it.encode())) }
    }

    @Test
    fun readsCodesFromOtherApps() {
        assertEquals(
            WifiCredentials("Net", "pass:word", Security.WPA),
            WifiCredentials.parse("WIFI:S:Net;T:WPA2;P:pass:word;H:false;")
        )
        assertEquals(Security.NONE, WifiCredentials.parse("WIFI:S:Open;;")!!.security)
        assertNull(WifiCredentials.parse("https://example.com"))
        assertNull(WifiCredentials.parse("WIFI:T:WPA;P:x;;"))
        assertNull(WifiCredentials.parse("WIFI:T:WPA2-EAP;S:Work;;"))
    }

    @Test
    fun explainsUnusableDetails() {
        assertEquals(Problem.SSID_MISSING, WifiCredentials("", "password", Security.WPA).problem())
        assertEquals(Problem.SSID_TOO_LONG, WifiCredentials("é".repeat(17), "password", Security.WPA).problem())
        assertEquals(Problem.PASSWORD_MISSING, WifiCredentials("a", "", Security.WEP).problem())
        assertEquals(Problem.PASSWORD_LENGTH, WifiCredentials("a", "short", Security.WPA).problem())
        assertNull(WifiCredentials("a", "0f".repeat(32), Security.WPA).problem())
        assertNull(WifiCredentials("a", "", Security.NONE).problem())
    }

    @Test
    fun csvQuotesTextAndDisarmsFormulas() {
        assertEquals("1,,\"a \"\"b\"\", c\"\r\n", Csv.encode(listOf(listOf(1, null, "a \"b\", c"))))
        assertEquals("-60,\"'=1+1\"\r\n", Csv.encode(listOf(listOf(-60, "=1+1"))))
    }
}
