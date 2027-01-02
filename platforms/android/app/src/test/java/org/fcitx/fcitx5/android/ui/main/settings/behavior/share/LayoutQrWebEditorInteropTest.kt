/* SPDX-License-Identifier: LGPL-2.1-or-later */
package org.fcitx.fcitx5.android.ui.main.settings.behavior.share

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.tukaani.xz.MemoryLimitException

/** 网页编辑器（assets/webeditor 的 compressQrPayload）生成的二维码必须能在手机上导入。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Config.OLDEST_SDK], application = Application::class)
class LayoutQrWebEditorInteropTest {
    @Test fun importsQrGeneratedByWebEditor() {
        assertEquals(LAYOUT_JSON, LayoutQrTransferCodec.decodeChunksToJson(listOf(WEB_LEVEL_2)))
    }

    /** 9 级压缩声明 64 MiB 字典，超出解码器的内存上限；网页端不能再用高压缩级别。 */
    @Test fun rejectsOversizedDictionary() {
        assertThrows(MemoryLimitException::class.java) {
            LayoutQrTransferCodec.decodeChunksToJson(listOf(WEB_LEVEL_9))
        }
    }

    private companion object {
        const val LAYOUT_JSON =
            """{"default":[[{"type":"AlphabetKey","main":"q","alt":""},{"type":"AlphabetKey","main":"w","alt":""}],[{"type":"AlphabetKey","main":"a","alt":""}]]}"""

        // 两段数据都由真实的网页编辑器页面生成，内容相同，只有压缩级别不同。
        const val WEB_LEVEL_2 =
            "F5AQR1|L0123456789a|1/1|4281077734|_Td6WFoAAATm1rRGAgAhARIAAAAjuIcs4ACRAEldAD2IiIaT5n0aXm9" +
            "LYVTQN1E5irEGwamT8RuJ1VKWW-RNiQ6CTJhONIkdHhKbgT164TzYAAIf1540SneFNYzeSd2LB_kd5X9wUQAAAAAAu" +
            "NcEfxhI4WcAAWWSAQAAACFZFoixxGf7AgAAAAAEWVo"

        const val WEB_LEVEL_9 =
            "F5AQR1|L0123456789a|1/1|3615129663|_Td6WFoAAATm1rRGAgAhARwAAAAQz1jM4ACRAEhdAD2IiIaT5n0aXm9" +
            "LYVUL_FzTAVqe81-cxZxopG5PRczKikrnPtOBbMyUdAfJEaEHE_xBtoQwWQt3ywf0aB9ScUmAQWrL7-CUAAC41wR_G" +
            "EjhZwABZJIBAAAAhIpKQ7HEZ_sCAAAAAARZWg"
    }
}
