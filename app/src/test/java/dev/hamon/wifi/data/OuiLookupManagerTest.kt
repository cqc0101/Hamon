package dev.hamon.wifi.data

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OuiLookupManagerTest {
    @Test fun packagedPrefixesAndAddressFormsWorkOffline() = runBlocking {
        val lookup = OuiLookupManager(RuntimeEnvironment.getApplication())
        lookup.load()
        assertTrue(lookup.state.value.loaded)
        assertTrue(lookup.state.value.entries > 5000)
        val table = RuntimeEnvironment.getApplication().assets.open("oui.csv").bufferedReader().use(OuiLookupManager::parse)
        listOf("Cisco", "Huawei", "H3C", "Ruijie", "Ubiquiti", "TP-Link").forEach { vendor ->
            val prefix = table.entries.first { it.value == vendor }.key
            assertEquals(vendor, lookup.lookup(prefix + "112233"))
            assertEquals(vendor, lookup.lookup((prefix + "112233").chunked(2).joinToString(":")))
        }
        assertEquals("本地管理地址", lookup.lookup("02:00:00:00:00:01"))
        assertEquals("组播地址", lookup.lookup("FF:FF:FF:FF:FF:FF"))
        assertEquals("未知厂商", lookup.lookup("garbage"))
    }
    @Test fun parserSkipsHeaderBadRowsAndHandlesBom() {
        val table = OuiLookupManager.parse("\uFEFFprefix,vendor\n001122,Cisco\nbad,Huawei\n002233,\n".reader())
        assertEquals(mapOf("001122" to "Cisco"), table)
    }
}
