package com.kejipad.app

import com.kejipad.app.system.OemKeepAliveHelper
import com.kejipad.app.system.OemRomFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OemKeepAliveHelperTest {

    @Test
    fun `detectProfile identifies Xiaomi Redmi and POCO as HyperOS MIUI family`() {
        val xiaomi = OemKeepAliveHelper.detectProfile(manufacturer = "Xiaomi", brand = "Xiaomi")
        val redmi = OemKeepAliveHelper.detectProfile(manufacturer = "Xiaomi", brand = "Redmi")
        val poco = OemKeepAliveHelper.detectProfile(manufacturer = "Xiaomi", brand = "POCO")

        assertEquals(OemRomFamily.XIAOMI_HYPEROS, xiaomi.family)
        assertEquals(OemRomFamily.XIAOMI_HYPEROS, redmi.family)
        assertEquals(OemRomFamily.XIAOMI_HYPEROS, poco.family)
        assertTrue(xiaomi.backgroundPopupTitle.contains("后台弹出界面"))
        assertTrue(xiaomi.batteryDesc.contains("不是开始录音的前置条件"))
    }

    @Test
    fun `detectProfile identifies vivo and iQOO as OriginOS family`() {
        val iqoo = OemKeepAliveHelper.detectProfile(manufacturer = "vivo", brand = "iQOO")
        val vivo = OemKeepAliveHelper.detectProfile(manufacturer = "vivo", brand = "vivo")

        assertEquals(OemRomFamily.VIVO_ORIGINOS, iqoo.family)
        assertEquals(OemRomFamily.VIVO_ORIGINOS, vivo.family)
        assertTrue(iqoo.navTitle.contains("OriginOS"))
        assertTrue(iqoo.batteryDesc.contains("不是开始录音的前置条件"))
    }

    @Test
    fun `detectProfile identifies Lenovo as ZUI family and unknown OEM as generic`() {
        val lenovo = OemKeepAliveHelper.detectProfile(manufacturer = "LENOVO", brand = "Lenovo")
        val generic = OemKeepAliveHelper.detectProfile(manufacturer = "Google", brand = "Pixel")

        assertEquals(OemRomFamily.LENOVO_ZUI, lenovo.family)
        assertEquals(OemRomFamily.GENERIC, generic.family)
        assertTrue(lenovo.navTitle.contains("ZUI"))
        assertTrue(generic.navTitle.contains("保活"))
    }
    @Test
    fun `other tablets get the ordinary Android guidance without mandatory battery exemption`() {
        for (brand in listOf("Samsung", "HUAWEI", "HONOR", "OPPO", "Google")) {
            val profile = OemKeepAliveHelper.detectProfile(manufacturer = brand, brand = brand)
            assertEquals(OemRomFamily.GENERIC, profile.family)
            assertTrue(profile.cardSubtitle.contains("普通录音需要麦克风权限"))
            assertTrue(profile.batteryDesc.contains("不是开始录音的前置条件"))
        }
    }
}
