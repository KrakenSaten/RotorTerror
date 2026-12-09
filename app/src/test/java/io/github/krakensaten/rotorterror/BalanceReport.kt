/* SPDX-License-Identifier: Apache-2.0 */
package io.github.krakensaten.rotorterror

import org.junit.Test
import java.io.File

/** Writes the balance tables to app/build/reports/balance.md. */
class BalanceReport {
    @Test fun writeTheBalanceTables() {
        val seeds = intArrayOf(11, 222, 3333, 44444, 555555, 6666666)
        val rows = intArrayOf(1, 3, 5, 10, 15, 20, 25, 30)
        val max = 3 * Game.MAX_LEVEL
        val sb = StringBuilder("## Balance lab (M3 rules)\n\n")
        val economy = (0..2).map { Lab.run(it, 30, seeds, true, max) }
        sb.append(Lab.table("Economy (hull restored every frame)", economy, max, rows))
        sb.append("Wave at which every upgrade is owned (median): ")
        sb.append((0..2).joinToString("  ·  ") { "${Game.LEVELS[it]} ${Lab.median(economy[it].maxedAt)}" }).append("\n\n")
        for ((name, reaction) in listOf("sharp pilot (re-plans every 0.13 s)" to 8, "steady pilot (re-plans every 0.27 s)" to 16)) {
            val survival = (0..2).map { Lab.run(it, 40, seeds, false, max, reaction) }
            sb.append("Wave on which the $name is shot down (41 = survived 40 waves): ")
            sb.append((0..2).joinToString("  ·  ") { "${Game.LEVELS[it]} ${survival[it].reached.sorted()}" }).append("\n\n")
            for (d in 0..2) for (x in survival[d].deaths) println("${Game.LEVELS[d]} $name: $x")
        }
        File("build/reports").mkdirs()
        File("build/reports/balance.md").writeText(sb.toString())
        println(sb)
    }
}
