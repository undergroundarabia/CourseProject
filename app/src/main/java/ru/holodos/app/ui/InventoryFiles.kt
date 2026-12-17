package ru.holodos.app.ui

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.room.withTransaction
import kotlinx.coroutines.*
import ru.holodos.app.data.*
import ru.holodos.app.domain.*
import java.io.*
import java.time.LocalDate

object InventoryFiles {
    const val header = "productId;quantity;expiresOn;unit"
    data class Line(val id: Long,val qty: Double,val date: LocalDate)

    fun parse(input: InputStream, catalog: List<CatalogProduct>): List<Line> {
        val known = catalog.associateBy { it.id }
        val text = input.bufferedReader().use { reader ->
            val buf = CharArray(500001)
            var size=0
            while (size<buf.size) {
                val n=reader.read(buf,size,buf.size-size)
                if (n<0) break
                size+=n
            }
            require(size<buf.size) { "Файл слишком большой" }
            String(buf,0,size).removePrefix("\uFEFF")
        }
        val lines=text.lineSequence().filter { it.isNotBlank() }.toList()
        require(lines.size in 2..1001 && lines.first()==header) { "Нужны заголовок $header и от 1 до 1000 строк" }
        return lines.drop(1).mapIndexed { i,line ->
            try {
                val fields=line.split(';')
                require(fields.size==4)
                val product=known.getValue(fields[0].toLong())
                val qty=fields[1].replace(',','.').toDouble()
                val date=LocalDate.parse(fields[2])
                require(qty.isFinite() && qty>0 && qty<1e15 && product.baseUnit.name==fields[3] && date.year in 1900..9999)
                Line(product.id,qty,date)
            } catch (_:Exception) { throw IllegalArgumentException("Проверьте строку ${i+2}, код продукта, единицу и дату") }
        }
    }

    fun writeCsv(output:OutputStream, rows:List<PantryItem>) {
        output.bufferedWriter().use { w ->
            w.write("\uFEFF$header\r\n")
            for (p in rows) for (b in p.batches)
                w.write("${p.product.id};${b.quantity};${b.expiresOn};${p.product.baseUnit.name}\r\n")
        }
    }

    fun report(output:OutputStream, rows:List<PantryItem>) {
        val lines=rows.flatMap { p -> p.batches.map { p.product to it } }.sortedBy { it.second.expiresOn }
        val pages=lines.chunked(27).ifEmpty { listOf(emptyList()) }
        val doc=PdfDocument()
        try {
            val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            pages.forEachIndexed { index,part ->
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,index+1).create())
                fun put(s:String,x:Int,y:Int,size:Int=11,color:String="#183854",bold:Boolean=false) {
                    paint.textSize=size.toFloat()
                    paint.color=Color.parseColor(color)
                    paint.isFakeBoldText=bold
                    page.canvas.drawText(s,x.toFloat(),y.toFloat(),paint)
                }
                put("ХолодОС  /  Остатки продуктов",36,54,22,"#096D69",true)
                put("${LocalDate.now()}     •     Продуктов  ${rows.size}     •     Партий  ${lines.size}",36,83)
                listOf("Продукт","Количество","Годен до","Состояние").forEachIndexed { i,t ->
                    put(t,listOf(36,250,352,458)[i],122,12,bold=true)
                }
                part.forEachIndexed { i,(p,b) ->
                    val y=150+i*23
                    val days=b.expiresOn.toEpochDay()-LocalDate.now().toEpochDay()
                    val unit=when(p.baseUnit){ BaseUnit.GRAM->"г"; BaseUnit.PIECE->"шт."; else->"мл" }
                    val end=paint.breakText(p.name,true,193f,null)
                    put(if(end<p.name.length) p.name.take(end)+"…" else p.name,36,y)
                    put(formatAmount(b.quantity)+" "+unit,250,y)
                    put(b.expiresOn.toString(),352,y)
                    put(when { days<0 -> "Просрочено";days==0L -> "Сегодня";days<=3 -> "До 3 дней";else -> "В запасе" },
                        458,y,11,if(days<=3) "#AA3E25" else "#096D69")
                }
                put("Страница ${index+1} из ${pages.size}",36,805)
                doc.finishPage(page)
            }
            doc.writeTo(output)
        } finally { doc.close() }
    }
}

@Composable
fun FileButtons(repo:HolodRepository, user:DemoUser, catalog:List<CatalogProduct>) {
    if (!AccessControl.can(user,Permission.EDIT_PANTRY)) return
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<InventoryFiles.Line>?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun task(work:suspend ()->String) {
        if (busy) return
        busy=true
        scope.launch {
            val result=try { withContext(Dispatchers.IO){work()} }
                catch (e:Exception) { e.message ?: "Не удалось обработать файл" }
            busy=false
            if (result.isNotEmpty()) Toast.makeText(ctx,result,Toast.LENGTH_LONG).show()
        }
    }
    fun save(uri:Uri?,pdf:Boolean) {
        if (uri!=null) task {
            val rows=repo.getPantrySnapshot()
            requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use {
                if (pdf) InventoryFiles.report(it,rows) else InventoryFiles.writeCsv(it,rows)
            }
            "Файл сохранён"
        }
    }
    val csv=rememberLauncherForActivityResult(CreateDocument("text/csv")){save(it,false)}
    val pdf=rememberLauncherForActivityResult(CreateDocument("application/pdf")){save(it,true)}
    val read=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) task {
            val data=requireNotNull(ctx.contentResolver.openInputStream(uri)).use {InventoryFiles.parse(it,catalog)}
            withContext(Dispatchers.Main){pending=data}
            ""
        }
    }
    Text("Запасы",style=MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        TextButton({read.launch(arrayOf("*/*"))},enabled=!busy){Text("Импорт")}
        TextButton({csv.launch("HolodOS.csv")},enabled=!busy){Text("Экспорт CSV")}
        TextButton({pdf.launch("HolodOS.pdf")},enabled=!busy){Text("PDF")}
    }
    pending?.let { rows ->
        AlertDialog(onDismissRequest={pending=null},title={Text("Добавить партий: ${rows.size}?")},
            text={Text("Повторный импорт создаст дубликаты.")},
            confirmButton={TextButton({
                pending=null
                task {
                    repo.db.withTransaction {
                        val known=repo.db.holodDao().getCatalog().associateBy { it.id }
                        rows.forEach { row ->
                            require(known.getValue(row.id).baseUnit==catalog.first { it.id==row.id }.baseUnit.name)
                            repo.addProduct(row.id,row.qty,row.date,user.name)
                        }
                    }
                    "Добавлено партий: ${rows.size}"
                }
            }){Text("Добавить")}},dismissButton={TextButton({pending=null}){Text("Отмена")}})
    }
}
