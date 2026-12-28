package dev.arrowflow.levels
import dev.arrowflow.engine.*
import dev.arrowflow.domain.*
import org.junit.Test
import java.io.File
import kotlin.math.*

class ExportBookTest {
    @Test fun export() {
        val source=File("src/main/resources/arrowflow/legacy.af")
        val out=File("build/revised.af")
        out.printWriter().use { writer ->
            for(line in source.readLines()) {
                if(line.firstOrNull()?.isDigit()!=true) { writer.println(line);continue }
                val n=line.substringBefore("|").toInt()
                val t=DifficultyTarget.campaign(n)
                val diagram=when {
                    n<=3 -> line.substringAfterLast("|")
                    n==4 -> ".d/Db/rD/DE"
                    n==8 -> "Ra.bU/nNeDu/.sWc./..f.."
                    n==29 -> {
                        val mask="122222/132203/122031/132131/000001/.3322."
                        val dirs=mask.filter { it!='/' }.map { if(it=='.') -1 else it.digitToInt() }
                        Weave.decorate(dirs.toIntArray(),6,t,java.util.Random(n*1000003L))
                    }
                    n==10 || n==20 -> line.substringAfterLast("|")
                    else -> {
                        val width=when(n) {
                            15,20,25,30 -> 5
                            36,40,45,50,55 -> 6
                            60,65,70,75,80 -> 7
                            85,90,95,100 -> 8
                            else -> max(t.starts,sqrt(t.count*.74).roundToInt())
                        }
                        Weave.diagram(n*1000003L,width,t)
                    }
                }
                writer.println(line.substringBeforeLast("|")+"|"+diagram)
            }
        }
        org.junit.Assert.assertEquals(File("src/main/resources/arrowflow/campaign.af").readLines(),out.readLines())
    }
}