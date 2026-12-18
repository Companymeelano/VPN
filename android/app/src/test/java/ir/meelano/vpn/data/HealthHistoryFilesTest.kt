package ir.meelano.vpn.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HealthHistoryFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun deletesBothHistoryFormatsButNotVipOrFeed() {
        val dir = temp.newFolder()
        val paths = listOf("node-health.tsv", "node-health.tsv.tmp", "node-health-tunnel-v2.tsv", "node-health-tunnel-v2.tsv.tmp", "connection-history-v1.tsv", "connection-history-v1.tsv.tmp")
        paths.forEach { File(dir, it).writeText("private") }
        val vip = File(dir, "vip_local.txt").apply { writeText("preserve") }
        val feed = File(dir, "free.json").apply { writeText("preserve") }
        assertTrue(HealthHistoryFiles(dir).deleteAll())
        assertTrue(paths.none { File(dir, it).exists() })
        assertTrue(vip.isFile && feed.isFile)
        assertTrue(HealthHistoryFiles(dir).deleteAll())
    }

    @Test fun refusesToClaimSuccessForUnexpectedDirectory() {
        val dir = temp.newFolder()
        File(dir, "node-health.tsv").mkdir()
        assertFalse(HealthHistoryFiles(dir).deleteAll())
    }

    @Test fun erasureInvalidatesOldQueuedResults() {
        val epoch = HealthHistoryEpoch()
        val old = epoch.capture()
        epoch.invalidate()
        assertFalse(epoch.isCurrent(old))
        assertTrue(epoch.isCurrent(epoch.capture()))
    }

    @Test fun ledgerClearDropsMemoryAsWell() {
        val ledger = NodeHealthLedger()
        ledger.record("abcdef123456", true, 50, 100)
        ledger.clear()
        assertTrue(ledger.size() == 0 && ledger.get("abcdef123456") == null)
    }
}
