package com.kejipad.app.ui

import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kejipad.app.model.*
import java.io.File
import java.util.zip.*

@Composable
internal fun PaperOptions(
    current: StudyQuestionType,
    pool: List<StudyBankQuestion>,
    dismiss: () -> Unit,
    isWeakOrMissed: (StudyBankQuestion) -> Boolean = { it.isWeak },
    export: (List<StudyBankQuestion>, Boolean, Int, Boolean, Boolean, Boolean) -> Unit
) {
    var pdf by remember { mutableStateOf(true) }
    var parts by remember { mutableIntStateOf(0) }
    var kinds by remember { mutableStateOf(setOf(current)) }
    var space by remember { mutableStateOf(true) }
    var separate by remember { mutableStateOf(true) }
    var shuffle by remember { mutableStateOf(false) }
    val weakPool = pool.filter { it.starred || isWeakOrMissed(it) }
    var onlyWeak by remember { mutableStateOf(false) }
    val activePool = if (onlyWeak && weakPool.isNotEmpty()) weakPool else pool
    val list = activePool.filter { it.questionType in kinds }
    AlertDialog(onDismissRequest = dismiss, title = { Text("导出自测卷 · ${list.size} 题") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(pdf, { pdf=true }, { Text("PDF · 打印") })
                FilterChip(!pdf, { pdf=false }, { Text("Word · 编辑") })
            }
            listOf("试题与答案解析","仅试题","仅答案解析").forEachIndexed { i, label ->
                Row(Modifier.fillMaxWidth().clickable { parts=i }.padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(parts==i, null); Text(label, Modifier.padding(start=12.dp))
                }
            }
            HorizontalDivider()
            @Composable fun opt(label:String, checked:Boolean, set:(Boolean)->Unit) {
                Row(Modifier.fillMaxWidth().toggleable(checked, onValueChange=set).padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked,null); Text(label,Modifier.padding(start=12.dp))
                }
            }
            val weakEnabled = weakPool.isNotEmpty()
            Row(
                Modifier.fillMaxWidth().toggleable(
                    value = onlyWeak && weakEnabled,
                    enabled = weakEnabled,
                    onValueChange = { next ->
                        onlyWeak = next
                        if (next && weakPool.none { it.questionType in kinds }) {
                            kinds = weakPool.map { it.questionType }.toSet()
                        }
                    }
                ).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = onlyWeak && weakEnabled, onCheckedChange = null, enabled = weakEnabled)
                Text(
                    text = if (weakEnabled) "仅导错题与收藏（${weakPool.size} 题）" else "仅导错题与收藏（暂无）",
                    modifier = Modifier.padding(start = 12.dp),
                    color = if (weakEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            activePool.groupingBy { it.questionType }.eachCount().forEach { (k,n) ->
                opt("${k.label} · $n 题", k in kinds) { kinds=if(it) kinds+k else kinds-k }
            }
            HorizontalDivider()
            if(parts!=2) opt("预留答题空间",space){space=it}
            if(parts==0) opt("答案另起一页",separate){separate=it}
            opt("随机排列题目",shuffle){shuffle=it}
        }
    }, confirmButton={Button(enabled=list.isNotEmpty(), onClick={export(if(shuffle) list.shuffled() else list,pdf,parts,space,separate,onlyWeak && weakPool.isNotEmpty())}){Text("导出并分享")}},
        dismissButton={TextButton(onClick=dismiss){Text("取消")}})
}

internal object ReviewPaper {
    fun filename(course:String, scope:String, parts:Int, now:java.time.LocalDateTime = java.time.LocalDateTime.now()):String {
        val label = listOf("自测卷含解析","自测卷","参考答案与解析")[parts]
        val date = now.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        return listOf(course.take(24),scope.take(24),label,date).joinToString("_").replace("/", "-")
    }
    private data class Block(val lines:List<String>, val heading:Boolean=false, val page:Boolean=false, val centered:Boolean=false, val section:Boolean=false)
    fun write(file:File, title:String, items:List<StudyBankQuestion>, pdf:Boolean, parts:Int, space:Boolean, separate:Boolean, scope:String = "全部课次") {
        val sections = listOf(
            Triple(StudyQuestionType.CHOICE, "单项选择题", 2),
            Triple(StudyQuestionType.CLOZE, "填空题", 3),
            Triple(StudyQuestionType.SHORT_ANSWER, "简答题", 10)
        ).filter { group -> items.any { it.questionType == group.first } }
        val ordered = sections.flatMap { group -> items.filter { it.questionType == group.first } }
        val total = sections.sumOf { group -> group.third * items.count { it.questionType == group.first } }
        val blocks = mutableListOf<Block>()
        fun header(key: Boolean) {
            val label = if (key) "参考答案与解析" else "课程自测卷"
            blocks += Block(listOf("《$title》$label"), heading = true, page = key && parts == 0 && separate, centered = true)
            blocks += Block(listOf("$scope    共 ${items.size} 题    满分 $total 分"), centered = true)
            if (!key) blocks += Block(listOf("班级 __________    姓名 __________    学号 ______________    得分 ______"))
        }
        fun section(i: Int, q: StudyBankQuestion) {
            if (i > 0 && ordered[i-1].questionType == q.questionType) return
            val idx = sections.indexOfFirst { it.first == q.questionType }
            val (_, label, points) = sections[idx]
            val count = ordered.count { it.questionType == q.questionType }
            blocks += Block(listOf("${"一二三"[idx]}、$label（共 ${count} 题，每题 $points 分，共 ${count*points} 分）"), heading = true, section = true)
        }
        if (parts != 2) header(false)
        if(parts!=2) ordered.forEachIndexed { i,q ->
            section(i,q)
            val body=buildList {
                val prompt=if(q.questionType==StudyQuestionType.CLOZE)
                    StudyBankQuestion.parseClozeSegments(q.clozeTemplate).joinToString("") {
                        when(it) {
                            is ClozeSegment.Plain -> it.text
                            is ClozeSegment.Blank -> "（${it.index} ＿＿＿＿）"
                        }
                    } else q.stem
                add("${i+1}. $prompt" + if(q.questionType == StudyQuestionType.CHOICE) "  （    ）" else "")
                q.options.forEachIndexed { j,v -> add("    ${'A'+j}. $v") }
                if(q.questionType==StudyQuestionType.SHORT_ANSWER && space) repeat(q.rubricPoints.size.coerceIn(4,8)){add("_____________________________________________________")}
            }
            blocks.add(Block(body))
        }
        if(parts!=1) {
            header(true)
            ordered.forEachIndexed { i,q ->
                section(i,q)
                blocks.add(Block(buildList {
                    add("${i+1}. ${q.conceptName} · ${q.courseName}")
                    when(q.questionType){
                        StudyQuestionType.CLOZE -> add(StudyBankQuestion.parseClozeSegments(q.clozeTemplate).filterIsInstance<ClozeSegment.Blank>().joinToString("；"){"${it.index}. ${it.answer}"})
                        StudyQuestionType.CHOICE -> {
                            add("正确答案  ${'A'+q.correctIndex}")
                            q.optionReasons.forEachIndexed { j,r -> add("${'A'+j}. $r") }
                        }
                        StudyQuestionType.SHORT_ANSWER -> {
                            add(q.referenceAnswer)
                            q.rubricPoints.filterNot { it in q.referenceAnswer }.forEach { add("采分点  $it") }
                        }
                    }
                    if(q.explanation.isNotBlank()) add("解析："+q.explanation)
                    if(q.commonOmissions.isNotBlank()) add("易漏提醒  "+q.commonOmissions)
                    if(q.memoryTip.isNotBlank()) add("记忆提示  "+q.memoryTip)
                    if(q.sourceQuote.isNotBlank()) add("课堂依据  "+q.sourceQuote)
                }))
            }
        }
        if(pdf) printPdf(file,blocks) else word(file,blocks)
    }
    private fun printPdf(file:File,blocks:List<Block>) {
        val doc=PdfDocument()
        try {
            var number=0
            fun page()=doc.startPage(PdfDocument.PageInfo.Builder(595,842,++number).create()).also {
                val footer=TextPaint(1).apply { textSize=10f; textAlign=android.graphics.Paint.Align.CENTER }
                it.canvas.drawLine(48f,798f,547f,798f,footer)
                it.canvas.drawText("第 $number 页",297.5f,816f,footer)
            }
            var p=page()
            var y=46
            fun next(){doc.finishPage(p);p=page();y=46}
            blocks.forEachIndexed { index,b ->
                val text=b.lines.joinToString("\n")
                val paint=TextPaint(1).apply { textSize=if(b.section) 13f else if(b.heading) 18f else 11.5f; isFakeBoldText=b.heading }
                val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,499).setAlignment(if(b.centered) android.text.Layout.Alignment.ALIGN_CENTER else android.text.Layout.Alignment.ALIGN_NORMAL).setLineSpacing(4f,1f).build()
                val reserve = if (b.section) {
                    val nextText = blocks.getOrNull(index+1)?.lines?.joinToString("\n").orEmpty()
                    StaticLayout.Builder.obtain(nextText,0,nextText.length,TextPaint(1).apply {textSize=11.5f},499)
                        .setLineSpacing(4f,1f).build().height.coerceAtMost(650) + 12
                } else if (b.heading) 60 else 0
                if(b.page || (y>46 && y+layout.height+reserve>788)) next()
                var start=0
                while(start<layout.lineCount){
                    val top=layout.getLineTop(start)
                    var end=start
                    while(end<layout.lineCount && y+layout.getLineBottom(end)-top<=788) end++
                    if(end==start){next();continue}
                    val h=layout.getLineBottom(end-1)-top
                    p.canvas.apply {
                        save();clipRect(48,y,547,y+h);translate(48f,(y-top).toFloat());layout.draw(this);restore()
                    }
                    y+=h+12
                    start=end
                    if(start<layout.lineCount) next()
                }
            }
            doc.finishPage(p)
            file.outputStream().use { doc.writeTo(it) }
        } finally { doc.close() }
    }
    private fun word(file:File,blocks:List<Block>) {
        val ns="http://schemas.openxmlformats.org"
        val w="$ns/wordprocessingml/2006/main"
        val rel="$ns/officeDocument/2006/relationships"
        ZipOutputStream(file.outputStream()).use { z ->
            fun entry(path:String,xml:String){z.putNextEntry(ZipEntry(path));z.write(xml.toByteArray());z.closeEntry()}
            entry("[Content_Types].xml","""<Types xmlns="$ns/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/></Types>""")
            fun link(type:String,target:String)="""<Relationships xmlns="$ns/package/2006/relationships"><Relationship Id="rId1" Type="$rel/$type" Target="$target"/></Relationships>"""
            entry("_rels/.rels",link("officeDocument","word/document.xml"))
            entry("word/_rels/document.xml.rels",link("footer","footer1.xml"))
            entry("word/footer1.xml","""<w:ftr xmlns:w="$w"><w:p><w:pPr><w:jc w:val="center"/></w:pPr><w:r><w:t>第 </w:t></w:r><w:fldSimple w:instr="PAGE"/><w:r><w:t> 页</w:t></w:r></w:p></w:ftr>""")
            entry("word/document.xml",buildString {
                append("""<w:document xmlns:w="$w" xmlns:r="$rel"><w:body>""")
                blocks.forEach { b ->
                    val lines=b.lines.flatMap { it.lines() }
                    lines.forEachIndexed { i,line ->
                        append("<w:p><w:pPr>")
                        if(i<lines.lastIndex || b.heading || b.centered) append("<w:keepNext/>")
                        append("<w:keepLines/>")
                        if(i==0 && b.page) append("<w:pageBreakBefore/>")
                        append("""<w:spacing w:after="${if(i==lines.lastIndex) 220 else 60}" w:line="340" w:lineRule="auto"/>${if (b.centered) "<w:jc w:val=\"center\"/>" else ""}</w:pPr><w:r><w:rPr><w:rFonts w:ascii="Times New Roman" w:eastAsia="${if(b.heading) "黑体" else "宋体"}"/>""")
                        if(b.heading) append("<w:b/>")
                        append("""<w:sz w:val="${if(b.section) 26 else if(b.heading) 36 else 23}"/></w:rPr><w:t xml:space="preserve">""")
                        append(line.filter { it>=' ' }.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;"))
                        append("</w:t></w:r></w:p>")
                    }
                }
                append("""<w:sectPr><w:footerReference w:type="default" r:id="rId1"/><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1080" w:bottom="1080" w:left="1080" w:right="1080" w:header="560" w:footer="560" w:gutter="0"/></w:sectPr></w:body></w:document>""")
            })
        }
    }
}
