package ru.holodos.app

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import ru.holodos.app.data.cloud.*
import ru.holodos.app.ui.InventoryFiles
import java.time.LocalDate
import java.io.ByteArrayOutputStream
import java.util.UUID

class ServerTest {
    @Test fun twoAccountsAndReports() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("server")=="true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as HolodOSApplication
        suspend fun register(name:String) = FamilyApi(app,false).apply {
            login("${UUID.randomUUID()}@example.org",UUID.randomUUID().toString(),name,true)
        }
        val a=register("Мария")
        val b=register("Павел")
        val owner=FamilySync(app,a,a.call("create",JSONObject().put("name","Тест")))
        owner.connect(a.call("load"))
        val invite=a.call("invite")
        val member=FamilySync(app,b,b.call("join",invite))
        member.connect(b.call("load"))
        try {
            owner.repo.addProduct(1,750.0,LocalDate.now().plusDays(5),"Мария")
            assertTrue(runCatching { owner.repo.resetDemoStock(ru.holodos.app.domain.DemoAccounts.mother) }.isFailure)
            owner.sync()
            member.sync()
            val stock=member.repo.getPantrySnapshot()
            assertEquals(750.0,stock.single().totalQuantity,0.0)
            val csv=ByteArrayOutputStream()
            InventoryFiles.writeCsv(csv,stock)
            val rows=InventoryFiles.parse(csv.toByteArray().inputStream(),stock.map { it.product })
            assertEquals(750.0,rows.single().qty,0.0)
            val pdf=ByteArrayOutputStream()
            InventoryFiles.report(pdf,stock)
            assertEquals("%PDF",String(pdf.toByteArray(),0,4))
            member.repo.addProduct(3,2.0,LocalDate.now(),"Павел")
            owner.repo.addProduct(4,40.0,LocalDate.now(),"Мария")
            member.sync()
            owner.sync()
            assertTrue(owner.conflict.value)
            owner.sync(discard=true)
            assertFalse(owner.conflict.value)
            assertEquals(setOf(1L,3L),owner.repo.getPantrySnapshot().map { it.product.id }.toSet())
        } finally {
            a.call("logout")
            b.call("logout")
            owner.db.close()
            member.db.close()
        }
        Unit
    }
}
