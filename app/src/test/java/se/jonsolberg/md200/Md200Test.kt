package se.jonsolberg.md200

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import se.jonsolberg.md200.model.Ctl
import se.jonsolberg.md200.model.Md200
import se.jonsolberg.md200.model.Param
import se.jonsolberg.md200.model.Sound
import se.jonsolberg.md200.model.formatParam
import se.jonsolberg.md200.model.optionValue

class Md200Test {
    @Test fun slotLabelsMatchThePedalDisplay() {
        assertEquals(listOf("MAN", "M-1", "M-9", "M10", "M99", "M.00", "M.27"), listOf(0, 1, 9, 10, 99, 100, 127).map(Md200::slotLabel))
    }

    @Test fun defaultCcsAreValidAndUnique() {
        assertTrue(Ctl.entries.all { Md200.validCc(it.defaultCc) })
        assertEquals(Ctl.entries.size, Ctl.entries.map { it.defaultCc }.toSet().size)
    }

    @Test fun modeMemoriesFit() {
        assertEquals(12, Md200.MODES.size)
        assertEquals(127, Md200.MAX_MODE_BASE + Md200.MODES.size - 1)
    }

    @Test fun optionsCoverTheWholeRange() {
        val p = Param("", "", listOf("A", "B", "C"))
        assertEquals("A", formatParam(p, 0))
        assertEquals("B", formatParam(p, 64))
        assertEquals("C", formatParam(p, 127))
    }

    @Test fun choosingAnOptionShowsThatOption() {
        for (p in Md200.MODES.flatMap { listOf(it.p1, it.p2, it.p3) }) p.options?.forEachIndexed { i, o ->
            assertEquals(o, formatParam(p, optionValue(i, p.options!!.size)))
        }
    }

    @Test fun valuesAreClamped() = assertEquals(127, Sound().with(Ctl.P3, 300).p3)
}
