package io.github.makolay322.scan

import io.github.makolay322.scan.netscan.EsclClient
import io.github.makolay322.scan.netscan.EsclProtocol
import io.github.makolay322.scan.netscan.LanAddress
import io.github.makolay322.scan.netscan.ScannerDevice
import io.github.makolay322.scan.netscan.ScannerHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.net.InetAddress
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetScanTest {

    @Test
    fun lanAddressRulesAllowOnlyPrivateLanAndLinkLocal() {
        // Allowed private IPv4 + link-local + IPv6 ULA/link-local + IPv4-mapped private
        assertTrue(LanAddress.isLan(InetAddress.getByName("10.0.1.5")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("172.16.0.1")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("172.31.255.254")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("192.168.1.20")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("169.254.10.20")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("fd12:3456:789a::1")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("fe80::1")))
        assertTrue(LanAddress.isLan(InetAddress.getByName("::ffff:192.168.1.42")))

        // Rejected: loopback, CGNAT, public, multicast, outside 172.16/12
        assertFalse(LanAddress.isLan(InetAddress.getByName("127.0.0.1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("::1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("100.64.0.1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("172.15.0.1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("172.32.0.1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("8.8.8.8")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("1.1.1.1")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("224.0.0.251")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("2606:4700:4700::1111")))
        assertFalse(LanAddress.isLan(InetAddress.getByName("::ffff:8.8.8.8")))
    }

    @Test
    fun esclCapabilitiesStatusAndSettingsXmlRoundTrip() {
        val capsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <scan:ScannerCapabilities xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03" xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">
              <pwg:Version>2.63</pwg:Version>
              <pwg:MakeAndModel>Test MFP 3000</pwg:MakeAndModel>
              <scan:Platen>
                <scan:PlatenInputCaps>
                  <scan:MaxWidth>2550</scan:MaxWidth>
                  <scan:MaxHeight>3508</scan:MaxHeight>
                  <scan:SettingProfiles>
                    <scan:SettingProfile>
                      <scan:ColorModes>
                        <scan:ColorMode>RGB24</scan:ColorMode>
                        <scan:ColorMode>Grayscale8</scan:ColorMode>
                      </scan:ColorModes>
                      <scan:DocumentFormats>
                        <pwg:DocumentFormat>image/jpeg</pwg:DocumentFormat>
                        <scan:DocumentFormatExt>image/jpeg</scan:DocumentFormatExt>
                      </scan:DocumentFormats>
                      <scan:SupportedResolutions>
                        <scan:DiscreteResolutions>
                          <scan:DiscreteResolution>
                            <scan:XResolution>200</scan:XResolution>
                            <scan:YResolution>200</scan:YResolution>
                          </scan:DiscreteResolution>
                          <scan:DiscreteResolution>
                            <scan:XResolution>300</scan:XResolution>
                            <scan:YResolution>300</scan:YResolution>
                          </scan:DiscreteResolution>
                        </scan:DiscreteResolutions>
                      </scan:SupportedResolutions>
                    </scan:SettingProfile>
                  </scan:SettingProfiles>
                </scan:PlatenInputCaps>
              </scan:Platen>
              <scan:Adf>
                <scan:AdfSimplexInputCaps>
                  <scan:MaxWidth>2480</scan:MaxWidth>
                  <scan:MaxHeight>4200</scan:MaxHeight>
                  <scan:XResolutionRange><scan:Min>150</scan:Min><scan:Max>600</scan:Max><scan:Step>150</scan:Step></scan:XResolutionRange>
                </scan:AdfSimplexInputCaps>
                <scan:AdfOptions>
                  <scan:AdfOption>Duplex</scan:AdfOption>
                </scan:AdfOptions>
              </scan:Adf>
            </scan:ScannerCapabilities>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val caps = EsclProtocol.parseCapabilities(capsXml)
        assertEquals("2.63", caps.version)
        assertEquals("Test MFP 3000", caps.model)
        assertNotNull(caps.platen)
        assertTrue(caps.platen!!.supportsDpi(300))
        assertTrue(caps.platen!!.formatExt)
        assertEquals(EsclProtocol.MIME_JPEG, caps.platen!!.preferredFormat())
        assertNotNull(caps.adf)
        assertTrue(caps.adf!!.supportsDpi(150))
        assertTrue(caps.adf!!.supportsDpi(300))
        assertFalse(caps.adf!!.supportsDpi(200))
        assertNotNull(caps.duplexInput())

        val statusXml = """
            <scan:ScannerStatus xmlns:scan="http://schemas.hp.com/imaging/escl/2011/05/03" xmlns:pwg="http://www.pwg.org/schemas/2010/12/sm">
              <pwg:State>Idle</pwg:State>
              <scan:AdfState>ScannerAdfEmpty</scan:AdfState>
            </scan:ScannerStatus>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val status = EsclProtocol.parseStatus(statusXml)
        assertEquals("Idle", status.state)
        assertTrue(status.isAdfEmpty())

        val reqXml = EsclProtocol.buildScanSettings(
            caps = caps,
            input = caps.platen!!,
            feeder = false,
            duplex = false,
            colorMode = EsclProtocol.COLOR_RGB,
            dpi = 300,
        )
        assertTrue(reqXml.contains("<pwg:InputSource>Platen</pwg:InputSource>"))
        assertTrue(reqXml.contains("<scan:DocumentFormatExt>image/jpeg</scan:DocumentFormatExt>"))
    }

    @Test
    fun manualDeviceParsingAndLocationSanitization() {
        val dev = ScannerDevice.parseManual("https://192.168.1.50:8443/eSCL/")
        assertNotNull(dev)
        assertEquals("192.168.1.50", dev!!.host)
        assertEquals(8443, dev.httpsPort)
        assertEquals("/eSCL", dev.root())

        assertNull(ScannerDevice.parseManual("http://user:pass@192.168.1.50"))
        assertNull(ScannerDevice.parseManual("192.168.1.50?x=1"))

        // Even if scanner responds with an external host in Location, only path is extracted
        val path = EsclClient.sanitizeJobPath("/eSCL/ScanJobs", "https://evil.example/eSCL/ScanJobs/42/")
        assertEquals("/eSCL/ScanJobs/42", path)
    }

    @Test
    fun rawHttpClientParsesChunkedAndContentLengthResponses() {
        val chunked = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n5\r\nHello\r\n6\r\n World\r\n0\r\n\r\n"
        val r1 = ScannerHttpClient.readResponse(ByteArrayInputStream(chunked.toByteArray()), "GET", null, 1024)
        assertEquals(200, r1.code)
        assertEquals("Hello World", String(r1.body!!, StandardCharsets.UTF_8))

        val fixed = "HTTP/1.1 201 Created\r\nLocation: /eSCL/ScanJobs/7\r\nContent-Length: 2\r\n\r\nOK"
        val r2 = ScannerHttpClient.readResponse(ByteArrayInputStream(fixed.toByteArray()), "POST", null, 1024)
        assertEquals(201, r2.code)
        assertEquals("/eSCL/ScanJobs/7", r2.header("location"))
        assertEquals("OK", String(r2.body!!, StandardCharsets.UTF_8))
    }
}
