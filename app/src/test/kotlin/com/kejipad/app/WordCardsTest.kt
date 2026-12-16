package com.kejipad.app

import androidx.compose.ui.geometry.Offset
import com.kejipad.app.ui.CardDrag
import com.kejipad.app.ui.nextSlot
import org.junit.Assert.*
import org.junit.Test

class WordCardsTest {
    @Test fun chooseAnyRemainingBlank() {
        val choices = listOf("甲","乙","丙")
        assertEquals("丙",nextSlot(choices,"丙"))
        assertEquals("乙",nextSlot(choices,"乙"))
        assertEquals("甲",nextSlot(choices.dropLast(1),"丙"))
        assertNull(nextSlot(emptyList(),"乙"))
    }
    @Test fun dragCanChangeDestinationOrCancel() {
        val drag = CardDrag()
        drag.label="丙"
        drag.zones["甲"]={ drag.finger.y in 1f..36f }
        drag.zones["丙"]={ drag.finger.y in 90f..126f }
        drag.move(Offset(30f,104f))
        assertEquals("丙",drag.hover)
        drag.move(Offset(30f,20f))
        assertEquals("甲",drag.hover)
        drag.move(Offset(30f,61f))
        assertNull(drag.hover)
        drag.clear()
        assertNull(drag.label)
    }
}
